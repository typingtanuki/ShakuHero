package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiPitchWithRegister
import com.shaku.hero.data.ShakuhachiSequencePitchMapper
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.roundToInt

/** Recovers supported octave aliases from stable, harmonic-confirmed pYIN evidence. */
internal object TranscriptionHarmonicCorrection {
  private const val MAX_EXCURSION_MS = 350
  private const val MIN_REGISTER_RATIO = 1.6f
  private const val CONTEXT_FRAMES = 3
  private const val CONTEXT_CENTS = 100.0
  private const val CANDIDATE_CENTS = 45.0

  // A clip-wide octave correction is unsafe unless one sustained pitch dominates the audio.
  private const val SUSTAINED_ALIAS_CENTS = 120.0
  private const val MIN_SUSTAINED_ALIAS_EVIDENCE = 0.001f
  private const val MIN_SUSTAINED_ALIAS_COVERAGE = 0.3
  private const val MIN_SUSTAINED_ALIAS_TARGET_SHARE = 0.6
  private const val MIN_SECOND_HARMONIC_POWER_RATIO = 0.002
  private const val SPECTRAL_ALIAS_CHECKS = 5
  private const val MIN_SUSTAINED_ALIAS_SPECTRAL_CHECKS = 2
  private const val MAX_SPECTRAL_GAP_MS = 400
  private const val MAX_SPECTRAL_TAIL_MS = 4_000
  private const val SPECTRAL_GAP_RELEASE_MS = 150
  private const val MIN_SPECTRAL_GAP_POWER_RATIO = 0.001
  private const val MIN_SPECTRAL_GAP_RMS = 0.001f
  private const val MAX_SPECTRAL_GAP_CENTS = 65.0
  private const val MAX_SPECTRAL_ONSET_LOOKBACK_MS = 300
  private const val MAX_SPECTRAL_TAIL_RMS_RISE = 1.5f
  private const val MIN_SPECTRAL_ONSET_POWER_RATIO = 0.01
  private const val LN_TWO = 0.6931471805599453

  fun correct(
    frames: List<PyinPitchDetector.FrameResult>,
    samples: FloatArray,
    sampleRate: Int,
    minimumRecoveryRms: Float,
    supportedPitches: List<ShakuhachiPitchWithRegister> = emptyList(),
    ensureActive: () -> Unit = {},
    sampleCount: Int = samples.size,
  ) {
    require(sampleCount in 0..samples.size)
    if (frames.size < CONTEXT_FRAMES * 2 + 1 || sampleCount == 0 || sampleRate <= 0) return
    ensureActive()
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
    recoverSustainedSuboctaveAlias(
      frames,
      samples,
      sampleCount,
      sampleRate,
      minimumRecoveryRms,
      supportedPitches,
      frameSize,
      window,
      weighted,
      peakPower,
      peakHz,
      ensureActive,
    )
    recoverSpectrallySupportedGaps(
      frames,
      samples,
      sampleCount,
      sampleRate,
      minimumRecoveryRms,
      supportedPitches,
      frameSize,
      window,
      weighted,
      peakPower,
      peakHz,
      ensureActive,
    )
    var index = CONTEXT_FRAMES
    while (index < frames.size - CONTEXT_FRAMES) {
      if (index % 128 == 0) ensureActive()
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
          frames[i].startSample.toLong() + frameSize > sampleCount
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
        frame.selected = supported ?: PyinPitchDetector.Candidate(replacementHz, 0f, 0f)
      }
    }
  }

  private fun recoverSpectrallySupportedGaps(
    frames: List<PyinPitchDetector.FrameResult>,
    samples: FloatArray,
    sampleCount: Int,
    sampleRate: Int,
    minimumRecoveryRms: Float,
    supportedPitches: List<ShakuhachiPitchWithRegister>,
    frameSize: Int,
    window: FloatArray,
    weighted: FloatArray,
    peakPower: DoubleArray,
    peakHz: DoubleArray,
    ensureActive: () -> Unit,
  ) {
    if (supportedPitches.isEmpty()) return
    val maximumGapSamples = sampleRate.toLong() * MAX_SPECTRAL_GAP_MS / 1_000
    val releaseSamples = sampleRate.toLong() * SPECTRAL_GAP_RELEASE_MS / 1_000
    var anchorHz = 0f
    var anchorSample = -1
    var unsupportedSamples = 0L
    var previousSample = -1
    frames.forEachIndexed { index, frame ->
      if (index % 128 == 0) ensureActive()
      val pitchHz = frame.selected.pitchHz
      if (pitchHz != null && frame.selected.periodicityEvidence >= 0.5f) {
        if (!isSupportedPitch(pitchHz, supportedPitches)) {
          anchorHz = 0f
          anchorSample = -1
        } else if (
          anchorHz <= 0f ||
          anchorSample < 0 ||
          frame.startSample.toLong() - anchorSample > maximumGapSamples
        ) {
          recoverSpectralOnset(
            frames,
            index,
            samples,
            sampleCount,
            sampleRate,
            minimumRecoveryRms,
            pitchHz,
            frameSize,
            window,
            weighted,
            peakPower,
            peakHz,
            ensureActive,
          )
          anchorHz = pitchHz
          anchorSample = frame.startSample
        } else if (centsDistance(pitchHz, anchorHz) > CANDIDATE_CENTS) {
          val anchorSupported =
            hasSpectralPitchSupport(
              samples,
              sampleCount,
              sampleRate,
              frame.startSample,
              frameSize,
              anchorHz,
              window,
              weighted,
              peakPower,
              peakHz,
            )
          val anchorPower = peakPower[1]
          val selectedSupported =
            hasSpectralPitchSupport(
              samples,
              sampleCount,
              sampleRate,
              frame.startSample,
              frameSize,
              pitchHz,
              window,
              weighted,
              peakPower,
              peakHz,
              MIN_SPECTRAL_ONSET_POWER_RATIO,
            )
          if (anchorSupported && (!selectedSupported || peakPower[1] < anchorPower * 1.5)) {
            frame.selected = PyinPitchDetector.Candidate(anchorHz, 0f, 0f)
          } else if (selectedSupported && (!anchorSupported || peakPower[1] >= anchorPower * 1.5)) {
            recoverSpectralOnset(
              frames,
              index,
              samples,
              sampleCount,
              sampleRate,
              minimumRecoveryRms,
              pitchHz,
              frameSize,
              window,
              weighted,
              peakPower,
              peakHz,
              ensureActive,
            )
            anchorHz = pitchHz
            anchorSample = frame.startSample
          }
        }
        unsupportedSamples = 0L
        previousSample = frame.startSample
        return@forEachIndexed
      }
      if (
        anchorHz <= 0f ||
        frame.signalRms < MIN_SPECTRAL_GAP_RMS ||
        frame.startSample < 0 ||
        frame.startSample.toLong() + frameSize > sampleCount ||
        frame.startSample - anchorSample > maximumGapSamples
      ) {
        anchorHz = 0f
        anchorSample = -1
        previousSample = frame.startSample
        return@forEachIndexed
      }
      val supported =
        hasSpectralPitchSupport(
          samples,
          sampleCount,
          sampleRate,
          frame.startSample,
          frameSize,
          anchorHz,
          window,
          weighted,
          peakPower,
          peakHz,
        )
      if (supported) {
        unsupportedSamples = 0L
      } else if (previousSample >= 0) {
        unsupportedSamples += (frame.startSample - previousSample).coerceAtLeast(0)
      }
      if (unsupportedSamples <= releaseSamples) {
        frame.selected = PyinPitchDetector.Candidate(anchorHz, 0f, 0f)
      } else {
        anchorHz = 0f
        anchorSample = -1
      }
      previousSample = frame.startSample
    }
    recoverTerminalSpectralTail(
      frames,
      samples,
      sampleCount,
      sampleRate,
      supportedPitches,
      frameSize,
      window,
      weighted,
      peakPower,
      peakHz,
      ensureActive,
    )
  }

  private fun recoverTerminalSpectralTail(
    frames: List<PyinPitchDetector.FrameResult>,
    samples: FloatArray,
    sampleCount: Int,
    sampleRate: Int,
    supportedPitches: List<ShakuhachiPitchWithRegister>,
    frameSize: Int,
    window: FloatArray,
    weighted: FloatArray,
    peakPower: DoubleArray,
    peakHz: DoubleArray,
    ensureActive: () -> Unit,
  ) {
    var anchorIndex = -1
    var anchorHz = 0f
    for (index in frames.indices) {
      if (index % 128 == 0) ensureActive()
      val frame = frames[index]
      val pitchHz = frame.selected.pitchHz
      if (
        pitchHz != null &&
        frame.selected.periodicityEvidence >= 0.5f &&
        isSupportedPitch(pitchHz, supportedPitches)
      ) {
        anchorIndex = index
        anchorHz = pitchHz
      }
    }
    if (anchorIndex < 0) return

    val maximumTailSamples = sampleRate.toLong() * MAX_SPECTRAL_TAIL_MS / 1_000
    val releaseSamples = sampleRate.toLong() * SPECTRAL_GAP_RELEASE_MS / 1_000
    val anchorSample = frames[anchorIndex].startSample
    val anchorRms = frames[anchorIndex].signalRms
    var lastSupportedSample = anchorSample
    var lastSupportedRms = anchorRms
    for (index in anchorIndex + 1 until frames.size) {
      if (index % 128 == 0) ensureActive()
      val frame = frames[index]
      val startSample = frame.startSample
      if (
        startSample < 0 ||
        startSample.toLong() + frameSize > sampleCount ||
        startSample.toLong() - anchorSample > maximumTailSamples
      ) {
        break
      }
      val pitchHz = frame.selected.pitchHz
      if (
        pitchHz != null &&
        frame.selected.periodicityEvidence >= 0.5f &&
        centsDistance(pitchHz, anchorHz) > MAX_SPECTRAL_GAP_CENTS
      ) {
        break
      }
      val energyIsContinuous =
        frame.signalRms > 0f &&
          frame.signalRms <= anchorRms * MAX_SPECTRAL_TAIL_RMS_RISE &&
          frame.signalRms <= lastSupportedRms * MAX_SPECTRAL_TAIL_RMS_RISE
      if (
        energyIsContinuous &&
        hasSpectralPitchSupport(
          samples,
          sampleCount,
          sampleRate,
          startSample,
          frameSize,
          anchorHz,
          window,
          weighted,
          peakPower,
          peakHz,
          MIN_SPECTRAL_ONSET_POWER_RATIO,
        )
      ) {
        frame.selected = PyinPitchDetector.Candidate(anchorHz, 0f, 0f)
        lastSupportedSample = startSample
        lastSupportedRms = frame.signalRms
      } else if (startSample.toLong() - lastSupportedSample > releaseSamples) {
        break
      }
    }
  }

  private fun recoverSpectralOnset(
    frames: List<PyinPitchDetector.FrameResult>,
    anchorIndex: Int,
    samples: FloatArray,
    sampleCount: Int,
    sampleRate: Int,
    minimumRecoveryRms: Float,
    pitchHz: Float,
    frameSize: Int,
    window: FloatArray,
    weighted: FloatArray,
    peakPower: DoubleArray,
    peakHz: DoubleArray,
    ensureActive: () -> Unit,
  ) {
    val earliestSample = frames[anchorIndex].startSample - sampleRate * MAX_SPECTRAL_ONSET_LOOKBACK_MS / 1_000
    for (index in anchorIndex - 1 downTo 0) {
      if (index % 32 == 0) ensureActive()
      val frame = frames[index]
      val selectedPitch = frame.selected.pitchHz
      if (
        selectedPitch != null &&
        frame.selected.periodicityEvidence >= 0.5f &&
        centsDistance(selectedPitch, pitchHz) > MAX_SPECTRAL_GAP_CENTS
      ) {
        break
      }
      if (
        frame.startSample < earliestSample ||
        frame.signalRms < minimumRecoveryRms ||
        frame.startSample < 0 ||
        frame.startSample.toLong() + frameSize > sampleCount
      ) {
        break
      }
      val supported =
        hasSpectralPitchSupport(
          samples,
          sampleCount,
          sampleRate,
          frame.startSample,
          frameSize,
          pitchHz,
          window,
          weighted,
          peakPower,
          peakHz,
          MIN_SPECTRAL_ONSET_POWER_RATIO,
        )
      if (!supported) break
      frame.selected = PyinPitchDetector.Candidate(pitchHz, 0f, 0f)
    }
  }

  private fun hasSpectralPitchSupport(
    samples: FloatArray,
    sampleCount: Int,
    sampleRate: Int,
    startSample: Int,
    frameSize: Int,
    pitchHz: Float,
    window: FloatArray,
    weighted: FloatArray,
    peakPower: DoubleArray,
    peakHz: DoubleArray,
    minimumPowerRatio: Double = MIN_SPECTRAL_GAP_POWER_RATIO,
  ): Boolean {
    if (startSample < 0 || startSample.toLong() + frameSize > sampleCount) return false
    var energy = 0.0
    for (offset in 0 until frameSize) {
      val value = samples[startSample + offset] * window[offset]
      weighted[offset] = value
      energy += value * value
    }
    if (energy <= 0.0 || !energy.isFinite()) return false
    findPeak(weighted, sampleRate, pitchHz.toDouble(), peakPower, peakHz, 1)
    return peakPower[1] >= energy * frameSize * minimumPowerRatio &&
      centsDistance(peakHz[1].toFloat(), pitchHz) <= MAX_SPECTRAL_GAP_CENTS
  }

  private fun recoverSustainedSuboctaveAlias(
    frames: List<PyinPitchDetector.FrameResult>,
    samples: FloatArray,
    sampleCount: Int,
    sampleRate: Int,
    minimumRecoveryRms: Float,
    supportedPitches: List<ShakuhachiPitchWithRegister>,
    frameSize: Int,
    window: FloatArray,
    weighted: FloatArray,
    peakPower: DoubleArray,
    peakHz: DoubleArray,
    ensureActive: () -> Unit,
  ) {
    if (supportedPitches.isEmpty()) return
    var activeFrameCount = 0
    frames.forEachIndexed { index, frame ->
      if (index % 128 == 0) ensureActive()
      if (frame.signalRms >= minimumRecoveryRms) {
        activeFrameCount++
        if (isSupportedPitch(frame.selected.pitchHz, supportedPitches)) return
      }
    }
    if (activeFrameCount < 8) return

    val targetIndices = IntArray(frames.size) { -1 }
    val candidatesByFrame = arrayOfNulls<PyinPitchDetector.Candidate>(frames.size)
    val targetCounts = IntArray(supportedPitches.size)
    val strongTargetCounts = IntArray(supportedPitches.size)
    frames.forEachIndexed { index, frame ->
      if (index % 128 == 0) ensureActive()
      if (frame.signalRms >= minimumRecoveryRms) {
        var bestCandidate =
          frame.selected.takeIf { candidate ->
            candidate.pitchHz != null && candidate.periodicityEvidence >= 0.5f
          }
        var bestTargetIndex =
          bestCandidate?.let { candidate ->
            closestSupportedPitchIndex(candidate.pitchHz!! * 2f, supportedPitches, SUSTAINED_ALIAS_CENTS)
          } ?: -1
        if (bestTargetIndex < 0) {
          bestCandidate = null
          for (candidate in frame.candidates) {
            val pitchHz = candidate.pitchHz ?: continue
            if (candidate.periodicityEvidence < MIN_SUSTAINED_ALIAS_EVIDENCE) continue
            val targetIndex = closestSupportedPitchIndex(pitchHz * 2f, supportedPitches, SUSTAINED_ALIAS_CENTS)
            if (
              targetIndex >= 0 &&
              candidate.periodicityEvidence > (bestCandidate?.periodicityEvidence ?: Float.NEGATIVE_INFINITY)
            ) {
              bestCandidate = candidate
              bestTargetIndex = targetIndex
            }
          }
        }
        if (bestCandidate != null) {
          targetIndices[index] = bestTargetIndex
          candidatesByFrame[index] = bestCandidate
          targetCounts[bestTargetIndex]++
          if (bestCandidate === frame.selected) strongTargetCounts[bestTargetIndex]++
        }
      }
    }

    val minimumMatchingFrames = (activeFrameCount * MIN_SUSTAINED_ALIAS_COVERAGE).roundToInt().coerceAtLeast(8)
    var bestTargetIndex = 0
    for (index in 1 until targetCounts.size) {
      if (targetCounts[index] > targetCounts[bestTargetIndex]) bestTargetIndex = index
    }
    var bestStrongTargetIndex = 0
    for (index in 1 until strongTargetCounts.size) {
      if (strongTargetCounts[index] > strongTargetCounts[bestStrongTargetIndex]) bestStrongTargetIndex = index
    }
    if (strongTargetCounts[bestStrongTargetIndex] >= minimumMatchingFrames) {
      bestTargetIndex = bestStrongTargetIndex
    }
    if (targetCounts[bestTargetIndex] < minimumMatchingFrames) return
    val totalStrongAliasCandidates = strongTargetCounts.sum()
    if (
      strongTargetCounts[bestStrongTargetIndex] < minimumMatchingFrames ||
      strongTargetCounts[bestStrongTargetIndex].toDouble() <
      totalStrongAliasCandidates * MIN_SUSTAINED_ALIAS_TARGET_SHARE
    ) {
      return
    }

    val targetFrequency = supportedPitches[bestTargetIndex].frequency
    var recoveryCandidate: PyinPitchDetector.Candidate? = null
    for (index in targetIndices.indices) {
      if (index % 128 == 0) ensureActive()
      if (targetIndices[index] == bestTargetIndex) {
        recoveryCandidate = candidatesByFrame[index]
        break
      }
    }
    val checkCount = minOf(SPECTRAL_ALIAS_CHECKS, strongTargetCounts[bestTargetIndex])
    var matchingRank = 0
    var checkIndex = 0
    var supportedChecks = 0
    frames.forEachIndexed { index, frame ->
      if (index % 128 == 0) ensureActive()
      val pitchHz = frame.selected.pitchHz
      if (
        targetIndices[index] == bestTargetIndex &&
        pitchHz != null &&
        frame.selected.periodicityEvidence >= 0.5f
      ) {
        val targetRank = if (checkCount <= 1) 0 else checkIndex * (strongTargetCounts[bestTargetIndex] - 1) / (checkCount - 1)
        if (matchingRank == targetRank) {
          if (
            hasSecondHarmonicSupport(
              frame,
              samples,
              sampleCount,
              sampleRate,
              frameSize,
              pitchHz,
              window,
              weighted,
              peakPower,
              peakHz,
            )
          ) {
            supportedChecks++
          }
          checkIndex++
        }
        matchingRank++
      }
    }
    if (supportedChecks < minOf(MIN_SUSTAINED_ALIAS_SPECTRAL_CHECKS, checkCount)) return

    frames.forEachIndexed { index, frame ->
      if (index % 128 == 0) ensureActive()
      if (frame.signalRms < minimumRecoveryRms) return@forEachIndexed
      val selectedFrequency = frame.selected.pitchHz
      if (selectedFrequency != null && centsDistance(selectedFrequency * 2f, targetFrequency) > SUSTAINED_ALIAS_CENTS) {
        return@forEachIndexed
      }
      val candidate = candidatesByFrame[index] ?: recoveryCandidate ?: return@forEachIndexed
      frame.selected =
        PyinPitchDetector.Candidate(
          targetFrequency,
          candidate.probability,
          candidate.periodicityEvidence,
        )
    }
  }

  private fun isSupportedPitch(
    frequencyHz: Float?,
    supportedPitches: List<ShakuhachiPitchWithRegister>,
  ): Boolean {
    if (frequencyHz == null) return false
    return supportedPitches.any { pitch -> centsDistance(frequencyHz, pitch.frequency) <= CANDIDATE_CENTS }
  }

  private fun closestSupportedPitchIndex(
    frequencyHz: Float,
    supportedPitches: List<ShakuhachiPitchWithRegister>,
    maximumCents: Double,
  ): Int {
    var bestIndex = -1
    var bestCost = Double.MAX_VALUE
    supportedPitches.forEachIndexed { index, pitch ->
      val error = centsDistance(frequencyHz, pitch.frequency)
      if (error <= maximumCents) {
        val cost = error + ShakuhachiSequencePitchMapper.fingeringCost(pitch.note, pitch.register)
        if (cost < bestCost) {
          bestIndex = index
          bestCost = cost
        }
      }
    }
    return bestIndex
  }

  private fun hasSecondHarmonicSupport(
    frame: PyinPitchDetector.FrameResult,
    samples: FloatArray,
    sampleCount: Int,
    sampleRate: Int,
    frameSize: Int,
    baseFrequencyHz: Float,
    window: FloatArray,
    weighted: FloatArray,
    peakPower: DoubleArray,
    peakHz: DoubleArray,
  ): Boolean {
    if (frame.startSample < 0 || frame.startSample + frameSize > sampleCount) return false
    var energy = 0.0
    for (offset in 0 until frameSize) {
      val value = samples[frame.startSample + offset] * window[offset]
      weighted[offset] = value
      energy += value * value
    }
    if (energy <= 0.0 || !energy.isFinite()) return false
    findPeak(weighted, sampleRate, baseFrequencyHz.toDouble(), peakPower, peakHz, 1)
    findPeak(weighted, sampleRate, baseFrequencyHz.toDouble() * 2.0, peakPower, peakHz, 2)
    return peakPower[2] >= energy * frameSize * MIN_SECOND_HARMONIC_POWER_RATIO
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
