package com.shaku.hero.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.time.TimeSource

/**
 * Expected-note detector using a small bank of Goertzel filters.
 *
 * Designed for fast, targeted detection (play-along/challenge):
 * - Center filter at expected frequency
 * - Two adjacent semitone offsets (±1/2 tone)
 * - Two adjacent whole-tone offsets (±1 tone)
 *
 * Uses a sliding window (overlapping blocks) to provide stable detection
 * while keeping latency under ~150ms for C3~C7.
 */
class GoertzelNoteDetector(
  private val windowMs: Int = 110,
  private val hopMs: Int = 20,
  private val volumeThreshold: Float = 5.0f, // Value between 0 (accept all) and 100 (reject all)
  private val minCenterToSideRatio: Float = 1.4f,
  private val useYinGuard: Boolean = false,
  private val yinMinConfidence: Float = 0.35f,
  private val yinMaxCentsDeviation: Float = 40f,
) : ExpectedNoteDetector {
  private val timeSource = TimeSource.Monotonic
  private val startMark = timeSource.markNow()

  private val maxWindowSamples = 8192
  private val minWindowSamples = 256

  private var lastDecision: ExpectedNoteDetector.DetectionResult? = null

  // Internal RMS threshold calculated from the 0-100 volumeThreshold
  private val rmsThreshold = volumeThreshold / 1000f

  private val yinDetector = YinPitchDetector()

  // Sliding window buffer
  private var buffer = FloatArray(0)
  private var bufferSize = 0
  private var bufferWriteIndex = 0
  private var bufferFill = 0
  private var pendingSamples = 0

  private var lastSampleRate = 0
  private var lastWindowSamples = 0
  private var lastHopSamples = 0

  private fun ensureBuffer(sampleRate: Int) {
    if (sampleRate == lastSampleRate && bufferSize > 0) return

    lastSampleRate = sampleRate
    val targetWindowSamples =
      (sampleRate * (windowMs / 1000.0)).toInt().coerceIn(minWindowSamples, maxWindowSamples)
    val targetHopSamples =
      (sampleRate * (hopMs / 1000.0)).toInt().coerceAtLeast(32).coerceAtMost(targetWindowSamples / 4)

    lastWindowSamples = targetWindowSamples
    lastHopSamples = targetHopSamples

    bufferSize = lastWindowSamples * 2
    buffer = FloatArray(bufferSize)
    bufferWriteIndex = 0
    bufferFill = 0
  }

  override fun detectExpectedNote(
    samples: FloatArray,
    sampleRate: Int,
    expectedFrequency: Float,
    precision: Float,
  ): ExpectedNoteDetector.DetectionResult {
    val timestamp = startMark.elapsedNow().inWholeMilliseconds
    if (samples.isEmpty() || expectedFrequency <= 0f || sampleRate <= 0) {
      return ExpectedNoteDetector.DetectionResult(false, 0f, null, 0f, timestamp)
    }

    ensureBuffer(sampleRate)
    writeSamples(samples)

    // If we don't have enough samples for a full window, return low confidence
    if (bufferFill < lastWindowSamples) {
      return ExpectedNoteDetector.DetectionResult(false, 0f, null, 0f, timestamp)
    }

    if (pendingSamples < lastHopSamples && lastDecision != null) {
      // Check if we have enough volume to justify keeping the last decision
      val recentWindow = readLatestWindow(lastHopSamples)
      val recentRms = calculateRms(recentWindow)
      if (recentRms >= rmsThreshold) {
        return lastDecision!!.copy(timestamp = timestamp)
      } else {
        // Low volume detected, reset last decision to avoid persisting old notes
        lastDecision = null
        return ExpectedNoteDetector.DetectionResult(false, 0f, null, 0f, timestamp)
      }
    }

    // Analyze the most recent window, stepping by hop size
    val window = readLatestWindow(lastWindowSamples)
    val result = analyzeWindow(window, sampleRate, expectedFrequency, precision, timestamp)
    pendingSamples = 0
    lastDecision = result
    return result
  }

  override fun reset() {
    bufferFill = 0
    bufferWriteIndex = 0
    pendingSamples = 0
    lastDecision = null
    yinDetector.reset()
  }

  private fun writeSamples(samples: FloatArray) {
    for (s in samples) {
      buffer[bufferWriteIndex] = s
      bufferWriteIndex = (bufferWriteIndex + 1) % bufferSize
      if (bufferFill < bufferSize) bufferFill++
    }
    pendingSamples += samples.size
  }

  private fun readLatestWindow(windowSize: Int): FloatArray {
    val window = FloatArray(windowSize)
    val startIndex = (bufferWriteIndex - windowSize + bufferSize) % bufferSize
    for (i in 0 until windowSize) {
      window[i] = buffer[(startIndex + i) % bufferSize]
    }
    return window
  }

  private fun analyzeWindow(
    window: FloatArray,
    sampleRate: Int,
    expectedFrequency: Float,
    precision: Float,
    timestamp: Long,
  ): ExpectedNoteDetector.DetectionResult {
    val rms = calculateRms(window)
    if (rms < rmsThreshold) {
      return ExpectedNoteDetector.DetectionResult(false, 0f, null, 0f, timestamp)
    }

    val windowed = applyHannWindow(window)

    val filterFrequencies = buildFilterFrequencies(expectedFrequency)
    val magnitudes = FloatArray(filterFrequencies.size)
    for (i in filterFrequencies.indices) {
      magnitudes[i] = goertzelMagnitude(windowed, sampleRate, filterFrequencies[i])
    }

    val centerIndex = 2
    val centerMag = magnitudes[centerIndex]
    val maxMag = magnitudes.maxOrNull() ?: 0f
    val totalMag = magnitudes.sum().coerceAtLeast(1e-6f)

    // Dominant frequency estimate from the strongest bin
    val maxIndex = magnitudes.indices.maxByOrNull { magnitudes[it] } ?: centerIndex
    val detectedFrequency = filterFrequencies[maxIndex]

    val dominantRatio = (maxMag / totalMag).coerceIn(0f, 1f)

    // Confidence: dominant energy relative to total energy (boosted for lower expected frequencies)
    val confidence = applyConfidenceBoost(dominantRatio, expectedFrequency)
    val proximity = (centerMag / max(maxMag, 1e-6f)).coerceIn(0f, 1f)

    val normalizedPrecision = precision.coerceIn(0f, 1f)
    val allowedBins = allowedBinsForPrecision(normalizedPrecision)
    val minDominantRatio = (0.25f + 0.35f * normalizedPrecision).coerceIn(0.25f, 0.6f)

    var sideMax = 0f
    var sideSum = 0f
    for (i in magnitudes.indices) {
      if (i == centerIndex) continue
      val mag = magnitudes[i]
      sideSum += mag
      if (mag > sideMax) sideMax = mag
    }
    val sideMean = (sideSum / (magnitudes.size - 1)).coerceAtLeast(1e-6f)
    val dominantMag = maxMag
    val dominantToSideRatio = (dominantMag / sideMean).coerceIn(0f, 100f)
    val dominantToSideMaxRatio = (dominantMag / max(sideMax, 1e-6f)).coerceIn(0f, 100f)
    val minCenterToSide =
      (minCenterToSideRatio + 0.4f * normalizedPrecision).coerceIn(minCenterToSideRatio, 3.0f)
    val passesSpectralGate =
      dominantToSideRatio >= minCenterToSide &&
        dominantToSideMaxRatio >= minCenterToSide

    val preliminaryPass =
      allowedBins.contains(maxIndex) &&
        confidence >= minDominantRatio &&
        passesSpectralGate

    val yinGuardPass =
      if (!useYinGuard) {
        true
      } else if (!preliminaryPass) {
        false
      } else {
        val yinResult = yinDetector.detectPitch(windowed, sampleRate)
        val yinPitch = yinResult.pitch
        if (yinPitch == null) {
          false
        } else {
          val centsOff = centsDifference(yinPitch, expectedFrequency)
          val maxCents =
            (yinMaxCentsDeviation + 35f * (1f - normalizedPrecision)).coerceAtLeast(20f)
          yinResult.confidence >= yinMinConfidence && centsOff <= maxCents
        }
      }

    val isExpected = preliminaryPass && yinGuardPass

    return ExpectedNoteDetector.DetectionResult(
      isExpected = isExpected,
      confidence = confidence,
      detectedFrequency = detectedFrequency,
      proximity = proximity,
      timestamp = timestamp,
    )
  }

  /**
   * Builds the 5 Goertzel filter frequencies:
   * [-1 tone, -1/2 tone, center, +1/2 tone, +1 tone]
   */
  private fun buildFilterFrequencies(centerFrequency: Float): FloatArray {
    val semitone = 2.0.pow(1.0 / 12.0)
    val halfTone = semitone.pow(0.5)
    val wholeTone = semitone.pow(2.0)

    val downHalf = (centerFrequency / halfTone).toFloat()
    val upHalf = (centerFrequency * halfTone).toFloat()
    val downWhole = (centerFrequency / wholeTone).toFloat()
    val upWhole = (centerFrequency * wholeTone).toFloat()

    return floatArrayOf(downWhole, downHalf, centerFrequency, upHalf, upWhole)
  }

  /**
   * Map precision to allowed bins:
   * - 1.0 => only center
   * - 0.5 => center ± 1/2 tone
   * - 0.0 => center ± 1/2 tone ± 1 tone
   */
  private fun allowedBinsForPrecision(precision: Float): Set<Int> =
    when {
      precision >= 0.8f -> setOf(2) // center only
      precision >= 0.5f -> setOf(1, 2, 3) // ± half tone
      else -> setOf(0, 1, 2, 3, 4) // ± half and whole tone
    }

  private fun applyConfidenceBoost(
    baseConfidence: Float,
    expectedFrequency: Float,
  ): Float {
    if (expectedFrequency <= 0f) return baseConfidence.coerceIn(0f, 1f)

    // Boost confidence for lower frequencies (below C6), capped to avoid over-amplification.
    val reference = 1046.5f // C6
    val octaveDistance = kotlin.math.log2(reference / expectedFrequency).coerceAtLeast(0.0f)
    val boost = (0.35f * octaveDistance).coerceAtMost(0.65f)

    return (baseConfidence + boost).coerceIn(0f, 1f)
  }

  private fun calculateRms(samples: FloatArray): Float {
    var sum = 0f
    for (s in samples) sum += s * s
    return sqrt(sum / samples.size)
  }

  private fun applyHannWindow(samples: FloatArray): FloatArray {
    val n = samples.size
    if (n == 0) return samples
    val windowed = FloatArray(n)
    val denom = (n - 1).coerceAtLeast(1)
    for (i in 0 until n) {
      val w = 0.5f * (1f - cos((2.0 * PI * i) / denom))
      windowed[i] = samples[i] * w.toFloat()
    }
    return windowed
  }

  private fun centsDifference(
    frequency: Float,
    reference: Float,
  ): Float {
    if (frequency <= 0f || reference <= 0f) return Float.MAX_VALUE
    val ratio = (frequency / reference).toDouble()
    val cents = 1200.0 * (ln(ratio) / ln(2.0))
    return abs(cents).toFloat()
  }

  /**
   * Classic Goertzel magnitude for a target frequency.
   */
  private fun goertzelMagnitude(
    samples: FloatArray,
    sampleRate: Int,
    targetFreq: Float,
  ): Float {
    // Clamp to valid range
    val freq: Double = targetFreq.coerceIn(20f, (sampleRate / 2f) - 1f).toDouble()
    val normalizedFreq: Double = freq / sampleRate
    val omega: Double = 2.0 * PI * normalizedFreq
    val coeff: Double = 2.0 * cos(omega)

    var sPrev = 0.0
    var sPrev2 = 0.0
    for (x in samples) {
      val s = x + coeff * sPrev - sPrev2
      sPrev2 = sPrev
      sPrev = s
    }

    val real: Double = sPrev - sPrev2 * cos(omega)
    val imag: Double = sPrev2 * kotlin.math.sin(omega)
    val magnitude: Double = sqrt(real * real + imag * imag)

    // Normalize by window size to stabilize magnitudes across sample counts
    return (magnitude / samples.size).toFloat()
  }
}
