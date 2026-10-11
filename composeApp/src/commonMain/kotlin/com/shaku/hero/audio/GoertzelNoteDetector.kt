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
 * Designed for targeted play-along/challenge detection:
 * - Scores the expected frequency and nearby semitone offsets.
 * - Combines each candidate's fundamental and first three overtones.
 * - Rejects candidates whose harmonic salience is weak relative to input RMS.
 *
 * Uses a short sliding window; callback size limits the effective analysis hop.
 */
class GoertzelNoteDetector(
  private val windowMs: Int = 45,
  private val hopMs: Int = 10,
  private val volumeThreshold: Float = 5.0f, // Value between 0 (accept all) and 100 (reject all)
  private val minCenterToSideRatio: Float = 1.0f,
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
  private var analysisWindow = FloatArray(0)
  private var windowedWindow = FloatArray(0)
  private val filterFrequencies = FloatArray(5)
  private val magnitudes = FloatArray(5)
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
    analysisWindow = FloatArray(lastWindowSamples)
    windowedWindow = FloatArray(lastWindowSamples)
    bufferWriteIndex = 0
    bufferFill = 0
  }

  override fun detectExpectedNote(
    samples: FloatArray,
    sampleRate: Int,
    expectedFrequency: Float,
    precision: Float,
    expectedFrequencyRange: ClosedFloatingPointRange<Float>?,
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
      val recentRms = calculateLatestRms(lastHopSamples)
      if (recentRms >= rmsThreshold) {
        return lastDecision!!.copy(timestamp = timestamp)
      } else {
        // Low volume detected, reset last decision to avoid persisting old notes
        lastDecision = null
        return ExpectedNoteDetector.DetectionResult(false, 0f, null, 0f, timestamp)
      }
    }

    // Analyze the most recent window, stepping by hop size
    readLatestWindow(lastWindowSamples, analysisWindow)
    val result =
      analyzeWindow(analysisWindow, sampleRate, expectedFrequency, precision, timestamp, expectedFrequencyRange)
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

  private fun readLatestWindow(
    windowSize: Int,
    target: FloatArray,
  ) {
    val startIndex = (bufferWriteIndex - windowSize + bufferSize) % bufferSize
    for (i in 0 until windowSize) {
      target[i] = buffer[(startIndex + i) % bufferSize]
    }
  }

  private fun calculateLatestRms(windowSize: Int): Float {
    var sum = 0f
    val startIndex = (bufferWriteIndex - windowSize + bufferSize) % bufferSize
    for (i in 0 until windowSize) {
      val sample = buffer[(startIndex + i) % bufferSize]
      sum += sample * sample
    }
    return sqrt(sum / windowSize)
  }

  private fun analyzeWindow(
    window: FloatArray,
    sampleRate: Int,
    expectedFrequency: Float,
    precision: Float,
    timestamp: Long,
    expectedFrequencyRange: ClosedFloatingPointRange<Float>?,
  ): ExpectedNoteDetector.DetectionResult {
    val rms = calculateRms(window)
    if (rms < rmsThreshold) {
      return ExpectedNoteDetector.DetectionResult(false, 0f, null, 0f, timestamp)
    }

    applyHannWindow(window, windowedWindow)

    buildFilterFrequencies(expectedFrequency)
    for (i in filterFrequencies.indices) {
      magnitudes[i] = harmonicSalience(windowedWindow, sampleRate, filterFrequencies[i])
    }

    val centerIndex = 2
    val centerMag = magnitudes[centerIndex]
    var maxMag = 0f
    var maxIndex = centerIndex
    var totalMag = 0f
    for (i in magnitudes.indices) {
      val magnitude = magnitudes[i]
      totalMag += magnitude
      if (magnitude > maxMag) {
        maxMag = magnitude
        maxIndex = i
      }
    }
    totalMag = totalMag.coerceAtLeast(1e-6f)

    // Dominant frequency estimate from the strongest bin
    val detectedFrequency = filterFrequencies[maxIndex]

    val dominantRatio = (maxMag / totalMag).coerceIn(0f, 1f)

    // Confidence: dominant energy relative to total energy (boosted for lower expected frequencies)
    val confidence = applyConfidenceBoost(dominantRatio, expectedFrequency)
    val proximity = (centerMag / max(maxMag, 1e-6f)).coerceIn(0f, 1f)

    val normalizedPrecision = precision.coerceIn(0f, 1f)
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
    val harmonicConcentration = dominantMag / max(rms, 1e-6f)
    val minCenterToSide = minCenterToSideRatio
    val passesSpectralGate =
      dominantToSideRatio >= minCenterToSide &&
        dominantToSideMaxRatio >= minCenterToSide

    val isAllowedBin =
      when {
        expectedFrequencyRange != null -> true
        normalizedPrecision >= 0.8f -> maxIndex == centerIndex
        normalizedPrecision >= 0.5f -> maxIndex in 1..3
        else -> true
      }
    val preliminaryPass =
      isAllowedBin &&
        confidence >= minDominantRatio &&
        passesSpectralGate &&
        harmonicConcentration >= 0.15f

    val maxCents =
      (yinMaxCentsDeviation + 35f * (1f - normalizedPrecision)).coerceAtLeast(20f)
    val yinMinFrequency =
      expectedFrequencyRange?.start?.times(0.98f)
        ?: (expectedFrequency / 2.0.pow(maxCents / 1200.0)).toFloat()
    val yinMaxFrequency =
      expectedFrequencyRange?.endInclusive?.times(1.02f)
        ?: (expectedFrequency * 2.0.pow(maxCents / 1200.0)).toFloat()
    val yinResult =
      if (useYinGuard || expectedFrequencyRange != null) {
        yinDetector.detectPitch(windowedWindow, sampleRate, yinMinFrequency, yinMaxFrequency)
      } else {
        null
      }
    val yinPitch = yinResult?.pitch
    val yinGuardPass =
      when {
        expectedFrequencyRange != null ->
          yinPitch != null &&
            yinPitch in expectedFrequencyRange &&
            yinResult.confidence >= yinMinConfidence

        !useYinGuard -> true
        yinPitch == null -> false
        else -> {
          val centsOff = centsDifference(yinPitch, expectedFrequency)
          yinResult.confidence >= yinMinConfidence && centsOff <= maxCents
        }
      }

    val isExpected = preliminaryPass && yinGuardPass

    return ExpectedNoteDetector.DetectionResult(
      isExpected = isExpected,
      confidence = confidence,
      detectedFrequency = if (expectedFrequencyRange != null) yinPitch else detectedFrequency,
      proximity = proximity,
      timestamp = timestamp,
    )
  }

  /**
   * Builds the 5 Goertzel filter frequencies:
   * [-1 tone, -1/2 tone, center, +1/2 tone, +1 tone]
   */
  private fun buildFilterFrequencies(centerFrequency: Float) {
    val semitone = 2.0.pow(1.0 / 12.0)
    val halfTone = semitone.pow(0.5)
    val wholeTone = semitone.pow(2.0)

    val downHalf = (centerFrequency / halfTone).toFloat()
    val upHalf = (centerFrequency * halfTone).toFloat()
    val downWhole = (centerFrequency / wholeTone).toFloat()
    val upWhole = (centerFrequency * wholeTone).toFloat()

    filterFrequencies[0] = downWhole
    filterFrequencies[1] = downHalf
    filterFrequencies[2] = centerFrequency
    filterFrequencies[3] = upHalf
    filterFrequencies[4] = upWhole
  }

  private fun applyConfidenceBoost(
    baseConfidence: Float,
    expectedFrequency: Float,
  ): Float {
    if (expectedFrequency <= 0f) return baseConfidence.coerceIn(0f, 1f)

    val reference = 1046.5f
    val octaveDistance = kotlin.math.log2(reference / expectedFrequency).coerceAtLeast(0.0f)
    val boost = (0.35f * octaveDistance).coerceAtMost(0.65f)
    return (baseConfidence + boost).coerceIn(0f, 1f)
  }

  private fun calculateRms(samples: FloatArray): Float {
    var sum = 0f
    for (s in samples) sum += s * s
    return sqrt(sum / samples.size)
  }

  private fun applyHannWindow(
    samples: FloatArray,
    target: FloatArray,
  ) {
    val denom = (samples.size - 1).coerceAtLeast(1)
    for (i in samples.indices) {
      val w = 0.5f * (1f - cos((2.0 * PI * i) / denom))
      target[i] = samples[i] * w.toFloat()
    }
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

  private fun harmonicSalience(
    samples: FloatArray,
    sampleRate: Int,
    fundamental: Float,
  ): Float {
    var salience = 0f
    var weight = 1f
    for (harmonic in 1..4) {
      val frequency = fundamental * harmonic
      if (frequency >= sampleRate / 2f) break
      salience += goertzelMagnitude(samples, sampleRate, frequency) * weight
      weight *= 0.5f
    }
    return salience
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
