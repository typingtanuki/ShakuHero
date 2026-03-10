package com.shaku.hero.audio

import kotlin.math.abs
import kotlin.time.TimeSource

/**
 * Improved pitch detector using autocorrelation with parabolic interpolation,
 * better peak validation, and noise robustness.
 */
class SimplePitchDetector : PitchDetector {
  private var lastPitch: Float? = null
  private var lastConfidence: Float = 0.0f
  private var pitchVariance: Float = 100.0f

  // Minimum RMS power to even attempt detection
  private val minPowerThreshold = 0.01f
  private var confidenceThreshold = 0.15f

  private val timeSource = TimeSource.Monotonic

  override fun detectPitch(
    samples: FloatArray,
    sampleRate: Int,
  ): PitchDetector.PitchResult {
    val timestamp = timeSource.markNow().elapsedNow().inWholeMilliseconds
    
    if (samples.isEmpty()) {
      return PitchDetector.PitchResult(null, 0.0f, timestamp)
    }

    // Calculate RMS power to filter out silence/low noise
    val rms = calculateRMS(samples)
    if (rms < minPowerThreshold) {
      decayState()
      return PitchDetector.PitchResult(null, 0.0f, timestamp)
    }

    val normalizedSamples = normalizeSamples(samples)
    val filteredSamples = highPassFilter(normalizedSamples)
    val autocorrelation = calculateAutocorrelation(filteredSamples)

    val (pitch, confidence) = findPitchFromAutocorrelation(autocorrelation, sampleRate)

    if (pitch != null && confidence >= confidenceThreshold) {
      val smoothedPitch = applyAdaptiveSmoothing(pitch, confidence)
      return PitchDetector.PitchResult(smoothedPitch, confidence, timestamp)
    }

    decayState()
    return PitchDetector.PitchResult(null, 0.0f, timestamp)
  }

  private fun calculateRMS(samples: FloatArray): Float {
    var sum = 0.0f
    for (s in samples) sum += s * s
    return kotlin.math.sqrt(sum / samples.size)
  }

  private fun decayState() {
    lastConfidence *= 0.7f
    if (lastConfidence < 0.05f) {
      lastPitch = null
    }
  }

  override fun reset() {
    lastPitch = null
    lastConfidence = 0.0f
    pitchVariance = 100.0f
  }

  private fun applyAdaptiveSmoothing(
    currentPitch: Float,
    currentConfidence: Float,
  ): Float {
    val lastPitchVal = lastPitch ?: return currentPitch
    val pitchDiff = abs(currentPitch - lastPitchVal)

    // Penalize large jumps unless confidence is extremely high
    val stabilityWeight = if (pitchDiff > 50.0f && currentConfidence < 0.8f) 0.1f else 1.0f
    val confidenceWeight = currentConfidence.coerceIn(0f, 1f)

    pitchVariance = pitchVariance * 0.8f + (pitchDiff * pitchDiff) * 0.2f * (1.0f - confidenceWeight)

    val alpha = when {
      currentConfidence > 0.9f && pitchDiff < 10.0f -> 0.8f
      currentConfidence > 0.7f -> 0.5f
      pitchVariance < 20.0f -> 0.3f
      else -> 0.6f
    }

    val smoothedPitch = lastPitchVal * (1.0f - alpha) + currentPitch * alpha
    lastPitch = smoothedPitch
    lastConfidence = currentConfidence
    return smoothedPitch
  }

  private fun normalizeSamples(samples: FloatArray): FloatArray {
    val result = FloatArray(samples.size)
    var maxAbs = 0.0f
    for (s in samples) {
      val a = abs(s)
      if (a > maxAbs) maxAbs = a
    }
    if (maxAbs < 1e-7f) return FloatArray(samples.size)
    for (i in samples.indices) result[i] = samples[i] / maxAbs
    return result
  }

  private fun highPassFilter(samples: FloatArray): FloatArray {
    val result = FloatArray(samples.size)
    var prevInput = 0.0f
    var prevOutput = 0.0f
    // Alpha 0.96 for ~100Hz cutoff at 44.1kHz
    for (i in samples.indices) {
      val input = samples[i]
      val output = input - prevInput + 0.96f * prevOutput
      result[i] = output
      prevInput = input
      prevOutput = output
    }
    return result
  }

  private fun calculateAutocorrelation(samples: FloatArray): FloatArray {
    val n = samples.size
    val autocorrelation = FloatArray(n)
    val windowed = FloatArray(n)
    
    // Hann window
    for (i in 0 until n) {
      val w = 0.5f * (1.0f - kotlin.math.cos(2.0f * kotlin.math.PI.toFloat() * i / (n - 1)))
      windowed[i] = samples[i] * w
    }

    for (lag in 0 until n) {
      var sum = 0.0f
      for (i in 0 until n - lag) {
        sum += windowed[i] * windowed[i + lag]
      }
      autocorrelation[lag] = sum
    }
    return autocorrelation
  }

  private fun findPitchFromAutocorrelation(
    autocorrelation: FloatArray,
    sampleRate: Int,
  ): Pair<Float?, Float> {
    val n = autocorrelation.size
    val dc = autocorrelation[0]
    if (dc < 1e-7f) return Pair(null, 0f)

    // 50Hz to 2000Hz
    val minLag = (sampleRate / 2000).coerceAtLeast(2)
    val maxLag = (sampleRate / 50).coerceAtMost(n - 2)

    val candidates = mutableListOf<PeakCandidate>()
    for (lag in minLag..maxLag) {
      if (autocorrelation[lag] > autocorrelation[lag - 1] && 
          autocorrelation[lag] > autocorrelation[lag + 1]) {
        
        val valAtLag = autocorrelation[lag]
        val quality = calculateQuality(autocorrelation, lag)
        
        // Parabolic interpolation
        val alpha = autocorrelation[lag - 1]
        val beta = autocorrelation[lag]
        val gamma = autocorrelation[lag + 1]
        val p = 0.5f * (alpha - gamma) / (alpha - 2 * beta + gamma)
        val preciseLag = lag + p
        
        val confidence = (valAtLag / dc) * (0.4f + 0.6f * quality)
        candidates.add(PeakCandidate(preciseLag, valAtLag, quality, confidence))
      }
    }

    if (candidates.isEmpty()) return Pair(null, 0f)
    
    candidates.sortByDescending { it.confidence }
    
    // Octave error prevention: check if a smaller lag (higher freq) is "good enough"
    var best = candidates[0]
    for (i in 1 until candidates.size.coerceAtMost(5)) {
      if (candidates[i].lag < best.lag * 0.6f && candidates[i].confidence > best.confidence * 0.7f) {
        best = candidates[i]
      }
    }

    return Pair(sampleRate.toFloat() / best.lag, best.confidence)
  }

  private fun calculateQuality(ac: FloatArray, lag: Int): Float {
    val v = ac[lag]
    val sharpness = (2 * v - ac[lag - 1] - ac[lag + 1]) / (2 * v)
    
    var localMin = v
    for (i in (lag - 1) downTo maxOf(0, lag - 10)) {
      if (ac[i] < localMin) localMin = ac[i]
    }
    val prominence = (v - localMin) / v
    
    return (sharpness.coerceIn(0f, 1f) * 0.3f + prominence.coerceIn(0f, 1f) * 0.7f)
  }

  private data class PeakCandidate(val lag: Float, val valAtLag: Float, val quality: Float, val confidence: Float)
}
