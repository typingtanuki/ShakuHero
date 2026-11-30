package com.shaku.hero.audio

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.time.TimeSource

internal const val MIN_PITCH_DETECTION_RMS = 0.0001f

/**
 * Offline probabilistic YIN pitch analysis. Each frame retains several YIN-period candidates,
 * weighted by the mass of sampled YIN thresholds that accept them; a Viterbi pass then selects
 * the most likely voiced/unvoiced path across the complete recording.
 */
class PyinPitchDetector(
  private val minFrequencyHz: Float = 80f,
  private val maxFrequencyHz: Float = 2500f,
  private val frameSizeSamples: Int = 4096,
  private val maxCandidatesPerFrame: Int = 5,
) : PitchDetector {
  /** A frame-level pitch hypothesis. A null pitch represents the unvoiced hypothesis. */
  data class Candidate(
    val pitchHz: Float?,
    /** Normalized frame emission probability, before temporal decoding. */
    val probability: Float,
    /** Fraction of pYIN's weighted thresholds that accepted this periodic candidate. */
    val periodicityEvidence: Float = if (pitchHz == null) 0f else probability,
  )

  private data class CandidatePeak(
    val pitchHz: Float,
    val probabilityMass: Float,
    val periodicityEvidence: Float,
  )

  data class FrameResult(
    val startSample: Int,
    val candidates: List<Candidate>,
    /** Viterbi-selected candidate. Its probability is the frame emission probability. */
    var selected: Candidate,
    /** Source-frame RMS distinguishes an actual low-energy gap from an audible missed pitch. */
    val signalRms: Float,
  )

  private val startMark = TimeSource.Monotonic.markNow()

  init {
    require(minFrequencyHz > 0f && maxFrequencyHz > minFrequencyHz)
    require(frameSizeSamples >= 128)
    require(maxCandidatesPerFrame > 0)
  }

  /** Analyze successive [hopSizeSamples]-spaced frames, including a final partial frame. */
  fun analyze(
    samples: FloatArray,
    sampleRate: Int,
    hopSizeSamples: Int,
    minFrequencyHz: Float = this.minFrequencyHz,
    maxFrequencyHz: Float = this.maxFrequencyHz,
    sampleCount: Int = samples.size,
    ensureActive: () -> Unit = {},
  ): List<FrameResult> {
    require(hopSizeSamples > 0)
    require(sampleRate > 0)
    require(minFrequencyHz > 0f && maxFrequencyHz > minFrequencyHz)
    require(sampleCount in 0..samples.size)
    if (sampleCount == 0) return emptyList()

    val frames = ArrayList<FrameResult>((sampleCount + hopSizeSamples - 1) / hopSizeSamples)
    var start = 0
    var frameIndex = 0
    while (start < sampleCount) {
      if (frameIndex % 16 == 0) ensureActive()
      val end = min(sampleCount, start + frameSizeSamples)
      frames.add(analyzeFrame(samples, start, end, sampleRate, minFrequencyHz, maxFrequencyHz, ensureActive))
      if (start > Int.MAX_VALUE - hopSizeSamples) break
      start += hopSizeSamples
      frameIndex++
    }
    decode(frames, ensureActive)
    return frames
  }

  override fun detectPitch(
    samples: FloatArray,
    sampleRate: Int,
  ): PitchDetector.PitchResult = detectPitch(samples, sampleRate, minFrequencyHz, maxFrequencyHz)

  override fun detectPitch(
    samples: FloatArray,
    sampleRate: Int,
    minFrequencyHz: Float,
    maxFrequencyHz: Float,
  ): PitchDetector.PitchResult {
    val timestamp = startMark.elapsedNow().inWholeMilliseconds
    if (samples.isEmpty() || sampleRate <= 0) return PitchDetector.PitchResult(null, 0f, timestamp)
    val frame = analyzeFrame(samples, 0, min(samples.size, frameSizeSamples), sampleRate, minFrequencyHz, maxFrequencyHz)
    decode(listOf(frame))
    val selected = frame.selected
    return PitchDetector.PitchResult(selected.pitchHz, if (selected.pitchHz == null) 0f else selected.probability, timestamp)
  }

  override fun reset() = Unit

  private fun analyzeFrame(
    samples: FloatArray,
    start: Int,
    end: Int,
    sampleRate: Int,
    minHz: Float,
    maxHz: Float,
    ensureActive: () -> Unit = {},
  ): FrameResult {
    val length = end - start
    if (length < 128) return unvoiced(start)
    var power = 0.0
    for (i in start until end) {
      if ((i - start) % 4_096 == 0) ensureActive()
      power += samples[i] * samples[i]
    }
    val rms = kotlin.math.sqrt(power / length)
    if (rms < MIN_RMS) return unvoiced(start, rms.toFloat())

    val minLag = ceil(sampleRate / maxHz).toInt().coerceAtLeast(2)
    val maxLag = min((length / 2) - 1, (sampleRate / minHz).toInt())
    if (maxLag <= minLag) return unvoiced(start, rms.toFloat())

    val difference = FloatArray(maxLag + 1)
    for (lag in 1..maxLag) {
      if (lag % 32 == 0) ensureActive()
      var sum = 0.0
      val limit = end - start - lag
      for (i in 0 until limit) {
        val delta = samples[start + i] - samples[start + i + lag]
        sum += delta * delta
      }
      difference[lag] = sum.toFloat()
    }
    val cmndf = FloatArray(maxLag + 1)
    cmndf[0] = 1f
    var running = 0.0
    for (lag in 1..maxLag) {
      running += difference[lag]
      cmndf[lag] = if (running > 0.0) (difference[lag] * lag / running).toFloat() else 1f
    }

    val localMinima = ArrayList<Int>()
    for (lag in minLag..maxLag) {
      if (lag > minLag && cmndf[lag] > cmndf[lag - 1]) continue
      if (lag < maxLag && cmndf[lag] > cmndf[lag + 1]) continue
      localMinima.add(lag)
    }

    val candidateMass = FloatArray(maxLag + 1)
    val acceptedThresholdMass = FloatArray(maxLag + 1)
    var unvoicedMass = 0f
    for (thresholdIndex in thresholdWeights.indices) {
      val threshold = MIN_THRESHOLD + thresholdIndex * THRESHOLD_STEP
      var selectedLag = -1
      for (minimumIndex in localMinima.indices) {
        val lag = localMinima[minimumIndex]
        if (cmndf[lag] <= threshold) {
          selectedLag = lag
          break
        }
      }
      val mass = thresholdWeights[thresholdIndex] * (1f - ABSOLUTE_MINIMUM_PRIOR)
      if (selectedLag < 0) {
        unvoicedMass += mass
      } else {
        candidateMass[selectedLag] += mass
        acceptedThresholdMass[selectedLag] += mass
      }
    }

    var bestLag = minLag
    for (lag in minLag + 1..maxLag) if (cmndf[lag] < cmndf[bestLag]) bestLag = lag
    candidateMass[bestLag] += totalThresholdWeight * ABSOLUTE_MINIMUM_PRIOR

    val peaks = ArrayList<CandidatePeak>(localMinima.size)
    for (minimumIndex in localMinima.indices) {
      val lag = localMinima[minimumIndex]
      val mass = candidateMass[lag]
      if (mass <= 0f) continue
      val left = cmndf[lag - 1]
      val middle = cmndf[lag]
      val right = if (lag < maxLag) cmndf[lag + 1] else middle
      val denominator = left + right - 2f * middle
      val offset = if (abs(denominator) > 1e-7f) 0.5f * (left - right) / denominator else 0f
      val pitch = sampleRate / (lag + offset).coerceAtLeast(1f)
      if (pitch < minHz * 0.9942f || pitch > maxHz * 1.0058f) {
        unvoicedMass += mass
        continue
      }
      peaks.add(
        CandidatePeak(
          pitchHz = pitch.coerceIn(minHz, maxHz),
          probabilityMass = mass,
          periodicityEvidence = acceptedThresholdMass[lag] / totalThresholdWeight,
        ),
      )
    }
    peaks.sortByDescending { it.probabilityMass }
    while (peaks.size > maxCandidatesPerFrame) {
      unvoicedMass += peaks.removeAt(peaks.lastIndex).probabilityMass
    }

    var voicedMass = 0f
    for (peak in peaks) voicedMass += peak.probabilityMass
    val total = voicedMass + unvoicedMass
    val candidates = ArrayList<Candidate>(peaks.size + 1)
    for (peak in peaks) {
      candidates.add(
        Candidate(
          pitchHz = peak.pitchHz,
          probability = peak.probabilityMass / total,
          periodicityEvidence = peak.periodicityEvidence,
        ),
      )
    }
    candidates.add(Candidate(null, unvoicedMass / total))
    return FrameResult(start, candidates, candidates.last(), rms.toFloat())
  }

  private fun unvoiced(
    start: Int,
    signalRms: Float = 0f,
  ): FrameResult {
    val unvoiced = Candidate(null, 1f)
    return FrameResult(start, listOf(unvoiced), unvoiced, signalRms)
  }

  private fun decode(
    frames: List<FrameResult>,
    ensureActive: () -> Unit = {},
  ) {
    if (frames.isEmpty()) return
    var previousScores = FloatArray(frames[0].candidates.size)
    for (state in previousScores.indices) {
      previousScores[state] = ln(frames[0].candidates[state].probability.coerceAtLeast(MIN_PROBABILITY))
    }
    val backPointers = Array(frames.size) { IntArray(frames[it].candidates.size) }

    for (frameIndex in 1 until frames.size) {
      if (frameIndex % 256 == 0) ensureActive()
      val previous = frames[frameIndex - 1].candidates
      val current = frames[frameIndex].candidates
      val scores = FloatArray(current.size)
      for (state in current.indices) {
        val emission = ln(current[state].probability.coerceAtLeast(MIN_PROBABILITY))
        var bestScore = Float.NEGATIVE_INFINITY
        var bestPrevious = 0
        for (prior in previous.indices) {
          val score = previousScores[prior] + transitionLogProbability(previous[prior], current[state])
          if (score > bestScore) {
            bestScore = score
            bestPrevious = prior
          }
        }
        scores[state] = bestScore + emission
        backPointers[frameIndex][state] = bestPrevious
      }
      previousScores = scores
    }

    var state = 0
    for (candidate in 1 until previousScores.size) if (previousScores[candidate] > previousScores[state]) state = candidate
    for (frameIndex in frames.lastIndex downTo 0) {
      if ((frames.lastIndex - frameIndex) % 256 == 0) ensureActive()
      val frame = frames[frameIndex]
      frame.selected = frame.candidates[state]
      if (frameIndex > 0) state = backPointers[frameIndex][state]
    }
  }

  private fun transitionLogProbability(
    from: Candidate,
    to: Candidate,
  ): Float {
    if (from.pitchHz == null || to.pitchHz == null) {
      return ln(if (from.pitchHz == to.pitchHz) 0.8f else 0.5f)
    }
    val semitones = abs(12f * ln(to.pitchHz / from.pitchHz) / LN_TWO)
    return -0.5f * semitones * semitones / (TRANSITION_WIDTH_SEMITONES * TRANSITION_WIDTH_SEMITONES)
  }

  private companion object {
    const val MIN_RMS = MIN_PITCH_DETECTION_RMS
    const val MIN_THRESHOLD = 0.02f
    const val THRESHOLD_STEP = 0.01f
    const val THRESHOLD_COUNT = 49
    const val THRESHOLD_MEAN = 0.15f
    const val THRESHOLD_STD_DEV = 0.08f
    const val ABSOLUTE_MINIMUM_PRIOR = 0.01f
    private val thresholdWeights =
      FloatArray(THRESHOLD_COUNT) { index ->
        val threshold = MIN_THRESHOLD + index * THRESHOLD_STEP
        val z = (threshold - THRESHOLD_MEAN) / THRESHOLD_STD_DEV
        exp(-0.5f * z * z)
      }
    private val totalThresholdWeight = thresholdWeights.sum()
    const val MIN_PROBABILITY = 1e-9f
    const val TRANSITION_WIDTH_SEMITONES = 3f
    const val LN_TWO = 0.6931472f
  }
}
