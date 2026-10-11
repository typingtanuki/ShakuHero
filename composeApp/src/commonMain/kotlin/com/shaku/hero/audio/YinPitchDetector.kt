package com.shaku.hero.audio

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min
import kotlin.time.TimeSource

/**
 * YIN-based pitch detector optimized for tuner accuracy and stability.
 * Provides high accuracy and reliable confidence levels for both clean and noisy signals.
 */
class YinPitchDetector(
  private val minFrequencyHz: Float = 80f,
  private val maxFrequencyHz: Float = 2500f,
) : PitchDetector {
  init {
    require(minFrequencyHz > 0f && maxFrequencyHz > minFrequencyHz)
  }

  private var lastPitch: Float? = null
  private var lastConfidence: Float = 0.0f
  private var pitchVariance: Float = 100.0f

  private val minPowerThreshold = 0.005f
  private val yinThreshold = 0.15f
  private var differenceFunction = FloatArray(0)
  private var normalizedDifference = FloatArray(0)

  private val timeSource = TimeSource.Monotonic
  private val startMark = timeSource.markNow()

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
    if (samples.size < 128 || sampleRate <= 0) return PitchDetector.PitchResult(null, 0.0f, timestamp)

    // Filter out silence
    val rms = calculateRMS(samples)
    if (rms < minPowerThreshold) {
      decayState()
      return PitchDetector.PitchResult(null, 0.0f, timestamp)
    }

    // Restrict the search to the useful shakuhachi range to avoid spending time on impossible lags.
    if (minFrequencyHz <= 0f || maxFrequencyHz <= minFrequencyHz) {
      return PitchDetector.PitchResult(null, 0.0f, timestamp)
    }
    val maxLag = min((samples.size / 2) - 1, (sampleRate / minFrequencyHz).toInt())
    val minLag = ceil(sampleRate / maxFrequencyHz).toInt().coerceAtLeast(2)

    if (maxLag <= minLag) return PitchDetector.PitchResult(null, 0.0f, timestamp)

    ensureScratchCapacity(maxLag + 1)
    val diff = differenceFunction
    for (tau in 0..maxLag) {
      var sum = 0.0f
      for (i in 0 until (samples.size - tau)) {
        val d = samples[i] - samples[i + tau]
        sum += d * d
      }
      diff[tau] = sum
    }

    // Step 2: Cumulative mean normalized difference function (CMNDF)
    val cmndf = normalizedDifference
    cmndf[0] = 1.0f
    var runningSum = 0.0f
    for (tau in 1..maxLag) {
      runningSum += diff[tau]
      cmndf[tau] = if (runningSum > 0) diff[tau] / (runningSum / tau) else 1.0f
    }

    // Step 3 & 4: Absolute threshold and first local minimum
    var bestLag = -1
    for (tau in minLag..maxLag) {
      if (cmndf[tau] < yinThreshold) {
        bestLag = tau
        // Refine to the actual local minimum
        var t = tau + 1
        while (t < maxLag && cmndf[t] < cmndf[t - 1]) {
          bestLag = t
          t++
        }
        break
      }
    }

    // If no lag below threshold, use the global minimum in range
    if (bestLag == -1) {
      var minVal = 1.0f
      for (tau in minLag..maxLag) {
        if (cmndf[tau] < minVal) {
          minVal = cmndf[tau]
          bestLag = tau
        }
      }
    }

    if (bestLag == -1) {
      decayState()
      return PitchDetector.PitchResult(null, 0.0f, timestamp)
    }

    val minCmndf = cmndf[bestLag]

    // Parabolic interpolation for sub-sample accuracy
    val alpha = if (bestLag > 0) cmndf[bestLag - 1] else cmndf[bestLag]
    val beta = cmndf[bestLag]
    val gamma = if (bestLag < maxLag) cmndf[bestLag + 1] else cmndf[bestLag]
    val denom = alpha + gamma - 2 * beta
    val p = if (abs(denom) > 1e-7f) 0.5f * (alpha - gamma) / denom else 0f
    val preciseLag = bestLag + p

    val pitch = sampleRate.toFloat() / preciseLag
    // Allow interpolation error at an exact edge without returning an out-of-range pitch.
    if (pitch < minFrequencyHz * 0.9942f || pitch > maxFrequencyHz * 1.0058f) {
      decayState()
      return PitchDetector.PitchResult(null, 0.0f, timestamp)
    }
    val boundedPitch = pitch.coerceIn(minFrequencyHz, maxFrequencyHz)
    // Confidence is high if the minimum difference is low
    val confidence = (1.0f - minCmndf).coerceIn(0f, 1f)

    // Accept detection if it has reasonable confidence
    if (confidence > 0.2f) {
      val previousPitch = lastPitch
      val smoothedPitch =
        if (previousPitch != null && (previousPitch < minFrequencyHz || previousPitch > maxFrequencyHz)) {
          lastPitch = boundedPitch
          lastConfidence = confidence
          boundedPitch
        } else {
          applyAdaptiveSmoothing(boundedPitch, confidence)
        }
      return PitchDetector.PitchResult(smoothedPitch, confidence, timestamp)
    }

    decayState()
    return PitchDetector.PitchResult(null, 0.0f, timestamp)
  }

  private fun ensureScratchCapacity(size: Int) {
    if (differenceFunction.size < size) {
      differenceFunction = FloatArray(size)
      normalizedDifference = FloatArray(size)
    }
  }

  private fun calculateRMS(samples: FloatArray): Float {
    var sum = 0.0f
    for (s in samples) sum += s * s
    return kotlin.math.sqrt(sum / samples.size)
  }

  private fun decayState() {
    lastConfidence *= 0.8f
    if (lastConfidence < 0.05f) {
      lastPitch = null
      lastConfidence = 0f
    }
  }

  private fun applyAdaptiveSmoothing(
    currentPitch: Float,
    currentConfidence: Float,
  ): Float {
    val lastPitchVal = lastPitch
    if (lastPitchVal == null) {
      lastPitch = currentPitch
      lastConfidence = currentConfidence
      return currentPitch
    }
    val pitchDiff = abs(currentPitch - lastPitchVal)

    // Faster response for high confidence jumps (intentional note changes)
    val alpha =
      when {
        currentConfidence > 0.9f && pitchDiff > 20f -> 0.8f
        currentConfidence > 0.8f -> 0.5f
        currentConfidence > 0.5f -> 0.3f
        else -> 0.15f
      }

    val smoothedPitch = lastPitchVal * (1.0f - alpha) + currentPitch * alpha
    lastPitch = smoothedPitch
    lastConfidence = currentConfidence
    return smoothedPitch
  }

  override fun reset() {
    lastPitch = null
    lastConfidence = 0.0f
    pitchVariance = 100.0f
  }
}
