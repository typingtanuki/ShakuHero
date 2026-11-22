package com.shaku.hero.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.roundToInt

/** Corrects short common-period aliases for grouping, without changing the source pYIN hypotheses. */
internal object TranscriptionHarmonicCorrection {
  private const val MAX_EXCURSION_MS = 350
  private const val MIN_REGISTER_RATIO = 1.6f
  private const val CONTEXT_FRAMES = 3
  private const val CONTEXT_CENTS = 100.0
  private const val CANDIDATE_CENTS = 45.0
  private const val LN_TWO = 0.6931471805599453

  fun correct(
    frames: List<PyinPitchDetector.FrameResult>,
    samples: FloatArray,
    sampleRate: Int,
    minimumRecoveryRms: Float,
  ) {
    if (frames.size < CONTEXT_FRAMES * 2 + 1 || samples.isEmpty() || sampleRate <= 0) return
    val pitches = FloatArray(frames.size) { index -> frames[index].selected.pitchHz ?: 0f }
    val frameSize =
      (
        AudioTranscriptionAnalysisGeometry.FRAME_SIZE_SAMPLES.toDouble() * sampleRate /
          AudioTranscriptionAnalysisGeometry.REFERENCE_SAMPLE_RATE
      ).roundToInt().coerceAtLeast(128)
    val window = FloatArray(frameSize) { index -> (0.5 - 0.5 * cos(2.0 * PI * index / (frameSize - 1))).toFloat() }
    val weighted = FloatArray(frameSize)
    val peakPower = DoubleArray(5)
    val peakHz = DoubleArray(5)
    var index = CONTEXT_FRAMES
    while (index < frames.size - CONTEXT_FRAMES) {
      val leftPitch = pitches[index - 1]
      val pitch = pitches[index]
      if (
        !pitch.isFinite() ||
        (pitch > 0f && leftPitch < pitch * MIN_REGISTER_RATIO) ||
        !stableContext(frames, pitches, index - CONTEXT_FRAMES, index, minimumRecoveryRms)
      ) {
        index++
        continue
      }
      // An audible undecoded boundary can precede an alias. Include it in context, but never voice it.
      val start = index
      while (index < frames.size && (pitches[index] <= 0f || pitches[index] < leftPitch / MIN_REGISTER_RATIO)) index++
      val end = index
      if (
        end >= frames.size ||
        frames[end].startSample.toLong() - frames[start].startSample > sampleRate.toLong() * MAX_EXCURSION_MS / 1_000 ||
        !stableContext(frames, pitches, end, end + CONTEXT_FRAMES, minimumRecoveryRms)
      ) {
        continue
      }
      var audible = true
      for (i in start until end) {
        if (
          frames[i].signalRms < minimumRecoveryRms ||
          frames[i].startSample < 0 ||
          frames[i].startSample.toLong() + frameSize > samples.size
        ) {
          audible = false
        }
      }
      if (!audible) continue
      val rightPitch = pitches[end]
      for (i in start until end) {
        val frame = frames[i]
        val lowPitch = pitches[i]
        if (lowPitch <= 0f || !lowPitch.isFinite()) continue
        var energy = 0.0
        for (offset in 0 until frameSize) {
          val value = samples[frame.startSample + offset] * window[offset]
          weighted[offset] = value
          energy += value * value
        }
        if (energy <= 0.0 || !energy.isFinite()) continue
        for (harmonic in 1..4) {
          findPeak(weighted, sampleRate, lowPitch.toDouble() * harmonic, peakPower, peakHz, harmonic)
        }
        var strongest = 1
        for (harmonic in 2..4) if (peakPower[harmonic] > peakPower[strongest]) strongest = harmonic
        val maximum = peakPower[strongest]
        // A narrow spectral line must explain appreciable frame energy, not merely beat a noise bin.
        if (maximum < energy * frameSize * 0.08 || peakPower[1] >= maximum * 0.0001) continue
        var firstHarmonic = 2
        while (firstHarmonic < 4 && peakPower[firstHarmonic] < maximum * 0.1) firstHarmonic++
        var unsupportedLowerPeriods = true
        for (harmonic in 1 until firstHarmonic) {
          if (peakPower[harmonic] >= maximum * 0.0001) unsupportedLowerPeriods = false
        }
        if (!unsupportedLowerPeriods) continue
        val replacementHz = peakHz[firstHarmonic].toFloat()
        if (
          centsDistance(replacementHz, leftPitch) > CONTEXT_CENTS &&
          centsDistance(replacementHz, rightPitch) > CONTEXT_CENTS
        ) {
          continue
        }
        // Two comparably strong, non-octave-related lines support a common period, not a certain F0.
        var competing = 0.0
        for (harmonic in 2..4) {
          if (harmonic != firstHarmonic && harmonic % firstHarmonic != 0) {
            competing = maxOf(competing, peakPower[harmonic])
          }
        }
        if (peakPower[firstHarmonic] < competing * 2.0) continue
        var supported: PyinPitchDetector.Candidate? = null
        for (candidate in frame.candidates) {
          val candidateHz = candidate.pitchHz ?: continue
          if (
            candidate.periodicityEvidence >= 0.1f &&
            centsDistance(candidateHz, replacementHz) <= CANDIDATE_CENTS &&
            (supported == null || candidate.probability > supported.probability)
          ) {
            supported = candidate
          }
        }
        // Spectral recovery has no calibrated pYIN probability. Keep it reviewable, not falsely certain.
        frame.selected = supported ?: PyinPitchDetector.Candidate(replacementHz, 0f, 0f)
      }
    }
  }

  private fun stableContext(
    frames: List<PyinPitchDetector.FrameResult>,
    pitches: FloatArray,
    start: Int,
    end: Int,
    minimumRecoveryRms: Float,
  ): Boolean {
    if (start < 0 || end > frames.size) return false
    val reference = pitches[start]
    if (reference <= 0f || !reference.isFinite()) return false
    for (index in start until end) {
      if (
        frames[index].signalRms < minimumRecoveryRms ||
        frames[index].selected.periodicityEvidence < 0.5f ||
        pitches[index] <= 0f ||
        centsDistance(reference, pitches[index]) > CONTEXT_CENTS
      ) {
        return false
      }
    }
    return true
  }

  private fun findPeak(
    samples: FloatArray,
    sampleRate: Int,
    centerHz: Double,
    powers: DoubleArray,
    frequencies: DoubleArray,
    harmonic: Int,
  ) {
    val radius = maxOf(centerHz * 0.0473, sampleRate.toDouble() / samples.size)
    val low = maxOf(1.0, centerHz - radius)
    val high = minOf(sampleRate * 0.49, centerHz + radius)
    val step = maxOf(1.0, sampleRate.toDouble() / samples.size / 4.0)
    var frequency = low
    var bestPower = 0.0
    var bestHz = centerHz
    while (frequency <= high) {
      val coefficient = 2.0 * cos(2.0 * PI * frequency / sampleRate)
      var previous = 0.0
      var beforePrevious = 0.0
      for (sample in samples) {
        val next = sample + coefficient * previous - beforePrevious
        beforePrevious = previous
        previous = next
      }
      val power = maxOf(0.0, previous * previous + beforePrevious * beforePrevious - coefficient * previous * beforePrevious)
      if (power > bestPower) {
        bestPower = power
        bestHz = frequency
      }
      frequency += step
    }
    powers[harmonic] = bestPower
    frequencies[harmonic] = bestHz
  }

  private fun centsDistance(
    first: Float,
    second: Float,
  ): Double = abs(1_200.0 * ln(first.toDouble() / second) / LN_TWO)
}
