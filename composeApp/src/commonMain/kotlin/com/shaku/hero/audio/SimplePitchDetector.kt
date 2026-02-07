package com.shaku.hero.audio

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Simple pitch detector using autocorrelation
 */
class SimplePitchDetector : PitchDetector {
    
    private var lastPitch: Float? = null
    private var confidenceThreshold = 0.7f
    
    override fun detectPitch(samples: FloatArray, sampleRate: Int): PitchDetector.PitchResult {
        if (samples.isEmpty()) {
            return PitchDetector.PitchResult(null, 0.0f, System.currentTimeMillis())
        }
        
        // Normalize samples to [-1, 1] range
        val normalizedSamples = normalizeSamples(samples)
        
        // Apply simple high-pass filter to remove DC offset
        val filteredSamples = highPassFilter(normalizedSamples)
        
        // Calculate autocorrelation
        val autocorrelation = calculateAutocorrelation(filteredSamples)
        
        // Find pitch from autocorrelation
        val (pitch, confidence) = findPitchFromAutocorrelation(autocorrelation, sampleRate)
        
        val timestamp = System.currentTimeMillis()
        
        // Apply some smoothing
        if (pitch != null && lastPitch != null) {
            // Simple smoothing: blend current pitch with last pitch
            val smoothedPitch = lastPitch!! * 0.7f + pitch * 0.3f
            return PitchDetector.PitchResult(smoothedPitch, confidence, timestamp)
        }
        
        lastPitch = pitch
        return PitchDetector.PitchResult(pitch, confidence, timestamp)
    }
    
    override fun reset() {
        lastPitch = null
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
        
        // Simple high-pass filter: y[n] = x[n] - x[n-1] + 0.99 * y[n-1]
        for (i in samples.indices) {
            val input = samples[i]
            val output = input - prevInput + 0.99f * prevOutput
            result[i] = output
            prevInput = input
            prevOutput = output
        }
        
        return result
    }
    
    private fun calculateAutocorrelation(samples: FloatArray): FloatArray {
        val n = samples.size
        val autocorrelation = FloatArray(n)
        
        for (lag in 0 until n) {
            var sum = 0.0f
            for (i in 0 until n - lag) {
                sum += samples[i] * samples[i + lag]
            }
            autocorrelation[lag] = sum
        }
        
        return autocorrelation
    }
    
    private fun findPitchFromAutocorrelation(autocorrelation: FloatArray, sampleRate: Int): Pair<Float?, Float> {
        val n = autocorrelation.size
        
        // Find the first peak after the zero-lag peak
        var maxPeak = 0.0f
        var maxPeakLag = 0
        
        // Skip the first few lags (zero-lag and immediate neighbors)
        val minLag = (sampleRate / 1000).coerceAtLeast(10) // Minimum pitch ~100Hz
        val maxLag = (sampleRate / 50).coerceAtMost(n - 1)  // Maximum pitch ~50Hz
        
        for (lag in minLag until maxLag) {
            // Simple peak detection: current > previous and current > next
            if (autocorrelation[lag] > autocorrelation[lag - 1] && 
                autocorrelation[lag] > autocorrelation[lag + 1]) {
                
                if (autocorrelation[lag] > maxPeak) {
                    maxPeak = autocorrelation[lag]
                    maxPeakLag = lag
                }
            }
        }
        
        // Calculate confidence (normalized peak value)
        val confidence = if (autocorrelation[0] > 0) {
            maxPeak / autocorrelation[0]
        } else {
            0.0f
        }
        
        // Only return pitch if confidence is above threshold
        if (confidence > confidenceThreshold && maxPeakLag > 0) {
            val pitch = sampleRate.toFloat() / maxPeakLag.toFloat()
            return Pair(pitch, confidence)
        }
        
        return Pair(null, confidence)
    }
}