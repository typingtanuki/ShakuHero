package com.shaku.hero.audio

import kotlin.math.abs
import kotlin.time.TimeSource

/**
 * Simple pitch detector using autocorrelation
 */
class SimplePitchDetector : PitchDetector {
    private var lastPitch: Float? = null
    private var lastConfidence: Float = 0.0f
    private var pitchVariance: Float = 100.0f // Initial variance for Kalman-like smoothing

    private var confidenceThreshold = 0.5f

    private val timeSource = TimeSource.Monotonic

    override fun detectPitch(
        samples: FloatArray,
        sampleRate: Int,
    ): PitchDetector.PitchResult {
        if (samples.isEmpty()) {
            return PitchDetector.PitchResult(null, 0.0f, timeSource.markNow().elapsedNow().inWholeMilliseconds)
        }
        // Normalize samples to [-1, 1] range
        val normalizedSamples = normalizeSamples(samples)

        // Apply simple high-pass filter to remove DC offset
        val filteredSamples = highPassFilter(normalizedSamples)

        // Calculate autocorrelation
        val autocorrelation = calculateAutocorrelation(filteredSamples)

        // Find pitch from autocorrelation
        val (pitch, confidence) = findPitchFromAutocorrelation(autocorrelation, sampleRate)

        val timestamp = timeSource.markNow().elapsedNow().inWholeMilliseconds

        // Apply adaptive smoothing based on confidence and pitch stability
        if (pitch != null && lastPitch != null) {
            val smoothedPitch = applyAdaptiveSmoothing(pitch, confidence)
            return PitchDetector.PitchResult(smoothedPitch, confidence, timestamp)
        }

        // First detection - use raw value but with appropriate confidence
        lastPitch = pitch
        lastConfidence = confidence
        return PitchDetector.PitchResult(pitch, confidence, timestamp)
    }

    override fun reset() {
        lastPitch = null
        lastConfidence = 0.0f
        pitchVariance = 100.0f
    }

    /**
     * Apply adaptive smoothing based on confidence and pitch stability
     * Uses a Kalman-filter-like approach to balance responsiveness and stability
     */
    private fun applyAdaptiveSmoothing(currentPitch: Float, currentConfidence: Float): Float {
        val lastPitchVal = lastPitch ?: return currentPitch
        val lastConfidenceVal = lastConfidence
        
        // Calculate pitch difference from previous detection
        val pitchDiff = abs(currentPitch - lastPitchVal)
        
        // Update variance based on recent changes and confidence
        // High confidence + small change = low variance (stable)
        // Low confidence + large change = high variance (unstable)
        val confidenceWeight = currentConfidence * 0.5f + 0.5f // 0.5 to 1.0 range
        val stabilityWeight = maxOf(0.0f, 1.0f - pitchDiff / 100.0f) // Penalize large jumps
        
        pitchVariance = pitchVariance * 0.9f + // Decay old variance
                       (pitchDiff * pitchDiff) * 0.1f * (1.0f - confidenceWeight) * stabilityWeight
        
        // Adaptive smoothing factor based on confidence and stability
        // High confidence = trust current measurement more
        // Low variance = trust previous estimate more
        val alpha = when {
            currentConfidence > 0.8f && pitchDiff < 50.0f -> 0.6f // Fast response for confident, stable readings
            currentConfidence > 0.6f -> 0.4f // Moderate response for good confidence
            pitchVariance < 25.0f -> 0.3f // Slow response when very stable
            else -> 0.5f // Default balance
        }
        
        // Apply smoothing with adaptive weight
        val smoothedPitch = lastPitchVal * (1.0f - alpha) + currentPitch * alpha
        
        // Update state for next iteration
        lastPitch = smoothedPitch
        lastConfidence = currentConfidence
        
        return smoothedPitch
    }

    private fun normalizeSamples(samples: FloatArray): FloatArray {
        val result = FloatArray(samples.size)
        var maxAbs = 0.0f

        // Find maximum absolute value
        for (sample in samples) {
            val absSample = abs(sample)
            if (absSample > maxAbs) {
                maxAbs = absSample
            }
        }

        // Avoid division by zero
        if (maxAbs < 1e-6f) {
            return FloatArray(samples.size) { 0.0f }
        }

        // Normalize
        for (i in samples.indices) {
            result[i] = samples[i] / maxAbs
        }

        return result
    }

    private fun highPassFilter(samples: FloatArray): FloatArray {
        val result = FloatArray(samples.size)
        var prevInput = 0.0f
        var prevOutput = 0.0f

        // Improved high-pass filter with better DC removal
        // y[n] = x[n] - x[n-1] + 0.95 * y[n-1]
        // This provides better attenuation of low-frequency components while preserving audio quality
        for (i in samples.indices) {
            val input = samples[i]
            val output = input - prevInput + 0.95f * prevOutput
            result[i] = output
            prevInput = input
            prevOutput = output
        }

        return result
    }

    private fun calculateAutocorrelation(samples: FloatArray): FloatArray {
        val n = samples.size
        val autocorrelation = FloatArray(n)

        // Apply Hann window to reduce spectral leakage
        val windowedSamples = applyHannWindow(samples)

        for (lag in 0 until n) {
            var sum = 0.0f
            for (i in 0 until n - lag) {
                sum += windowedSamples[i] * windowedSamples[i + lag]
            }
            autocorrelation[lag] = sum
        }

        return autocorrelation
    }

    /**
     * Apply Hann window function to reduce spectral leakage
     * w(n) = 0.5 * (1 - cos(2*pi*n/(N-1)))
     */
    private fun applyHannWindow(samples: FloatArray): FloatArray {
        val result = FloatArray(samples.size)
        val n = samples.size
        
        for (i in 0 until n) {
            val denominator = if (n > 1) (n - 1).toFloat() else 1.0f
            val pi = kotlin.math.PI.toFloat()
            val windowValue = 0.5f * (1.0f - kotlin.math.cos(2.0f * pi * i.toFloat() / denominator))
            result[i] = samples[i] * windowValue
        }
        
        return result
    }

    private fun findPitchFromAutocorrelation(
        autocorrelation: FloatArray,
        sampleRate: Int,
    ): Pair<Float?, Float> {
        val n = autocorrelation.size

        // Skip the first few lags (zero-lag and immediate neighbors)
        val minLag = (sampleRate / 1000).coerceAtLeast(10) // Minimum pitch ~100Hz
        val maxLag = (sampleRate / 50).coerceAtMost(n - 1) // Maximum pitch ~50Hz

        // Find all candidate peaks with quality metrics
        val peakCandidates = mutableListOf<PeakCandidate>()
        
        for (lag in minLag until maxLag) {
            if (isValidPeak(autocorrelation, lag)) {
                val peakValue = autocorrelation[lag]
                val peakQuality = calculatePeakQuality(autocorrelation, lag)
                peakCandidates.add(PeakCandidate(lag, peakValue, peakQuality))
            }
        }

        // Select best candidate based on quality and magnitude
        if (peakCandidates.isNotEmpty()) {
            val bestCandidate = selectBestCandidate(peakCandidates, autocorrelation[0])
            val pitch = sampleRate.toFloat() / bestCandidate.lag.toFloat()
            return Pair(pitch, bestCandidate.confidence)
        }

        return Pair(null, 0.0f)
    }

    /**
     * Check if a lag position is a valid peak
     */
    private fun isValidPeak(autocorrelation: FloatArray, lag: Int): Boolean {
        // Basic peak condition: current > previous and current > next
        val isPeak = autocorrelation[lag] > autocorrelation[lag - 1] &&
                     autocorrelation[lag] > autocorrelation[lag + 1]
        
        // Additional validation: peak should be significantly above neighbors
        val neighborThreshold = 0.7f // Peak must be at least 30% higher than immediate neighbors
        val prevNeighbor = maxOf(autocorrelation[lag - 2], autocorrelation[lag - 1])
        val nextNeighbor = maxOf(autocorrelation[lag + 1], autocorrelation[lag + 2])
        
        return isPeak && 
               (autocorrelation[lag] > prevNeighbor * neighborThreshold) &&
               (autocorrelation[lag] > nextNeighbor * neighborThreshold)
    }

    /**
     * Calculate quality metric for a peak
     */
    private fun calculatePeakQuality(autocorrelation: FloatArray, lag: Int): Float {
        // Quality factors:
        // 1. Peak sharpness (how quickly it rises and falls)
        // 2. Peak prominence relative to surrounding area
        
        val peakValue = autocorrelation[lag]
        var quality = 0.0f
        
        // Factor 1: Sharpness - measure how steep the rise/fall is
        val leftSlope = if (lag > 2) {
            (peakValue - autocorrelation[lag - 2]) / 2.0f
        } else 0.0f
        
        val rightSlope = if (lag < autocorrelation.size - 3) {
            (autocorrelation[lag + 2] - peakValue) / 2.0f
        } else 0.0f
        
        val slopeQuality = minOf(leftSlope, -rightSlope).coerceAtLeast(0.0f)
        quality += slopeQuality * 0.3f // 30% weight
        
        // Factor 2: Prominence - peak relative to local minimum
        var leftMin = peakValue
        for (i in lag - 1 downTo maxOf(0, lag - 5)) {
            if (autocorrelation[i] < leftMin) {
                leftMin = autocorrelation[i]
            }
        }
        
        val prominence = peakValue - leftMin
        quality += (prominence / peakValue).coerceAtMost(1.0f) * 0.7f // 70% weight
        
        return quality.coerceIn(0.0f, 1.0f)
    }

    /**
     * Select best candidate based on confidence and quality
     */
    private fun selectBestCandidate(candidates: List<PeakCandidate>, dcValue: Float): PeakCandidate {
        var bestCandidate = candidates[0]
        var bestScore = 0.0f
        
        for (candidate in candidates) {
            // Calculate confidence based on peak magnitude and quality
            val peakConfidence = if (dcValue > 0) {
                candidate.peakValue / dcValue
            } else {
                0.0f
            }
            
            // Overall score: 60% confidence, 40% quality
            val score = peakConfidence * 0.6f + candidate.quality * 0.4f
            
            if (score > bestScore) {
                bestScore = score
                bestCandidate = candidate.copy(confidence = score)
            }
        }
        
        return bestCandidate
    }

    /**
     * Helper data class for peak candidates
     */
    private data class PeakCandidate(
        val lag: Int,
        val peakValue: Float,
        val quality: Float,
        val confidence: Float = 0.0f
    )
}
