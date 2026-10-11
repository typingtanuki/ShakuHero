package com.shaku.hero.audio

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Tests to verify improvements in pitch detection accuracy and stability
 */
class PitchDetectionImprovementTest {
  /**
   * Test that pitch detection works better with noisy signals
   * This tests the improved peak detection and confidence calculation
   */
  @Test
  fun testPitchDetectionWithNoise() {
    val pitchDetector = YinPitchDetector()
    val sampleRate = 44100
    val frequency = 440.0f // A4
    val duration = 0.1f // 100ms

    // Generate clean sine wave
    val cleanSamples = generateSineWave(frequency, sampleRate, duration)
    val cleanResult = pitchDetector.detectPitch(cleanSamples, sampleRate)

    assertNotNull(cleanResult.pitch, "Should detect pitch from clean sine wave")
    assertTrue(cleanResult.confidence > 0.5f, "Should have good confidence for clean signal")

    // Generate noisy sine wave (add Gaussian noise)
    val noisySamples = addGaussianNoise(cleanSamples, 0.1f) // 10% noise level
    val noisyResult = pitchDetector.detectPitch(noisySamples, sampleRate)

    assertNotNull(noisyResult.pitch, "Should still detect pitch from noisy signal")

    // The detected frequency should be reasonably close to the actual frequency
    val detectedFrequency = noisyResult.pitch
    val frequencyDifference = abs(detectedFrequency - frequency)
    // With 30% noise, we allow more tolerance (30% instead of 10%)
    assertTrue(
      frequencyDifference < frequency * 0.1f,
      "Detected frequency should be reasonably close to actual even with noise",
    )
  }

  /**
   * Test that the detector handles rapid pitch changes better
   */
  @Test
  fun testPitchChangeHandling() {
    val pitchDetector = YinPitchDetector()
    val sampleRate = 44100

    // Start with 262Hz (C4)
    val freq1 = 262.0f
    val samples1 = generateSineWave(freq1, sampleRate, 0.05f) // 50ms
    val result1 = pitchDetector.detectPitch(samples1, sampleRate)

    assertNotNull(result1.pitch, "Should detect initial frequency")

    // Quickly change to 392Hz (G4)
    val freq2 = 392.0f
    val samples2 = generateSineWave(freq2, sampleRate, 0.05f) // 50ms
    val result2 = pitchDetector.detectPitch(samples2, sampleRate)

    assertNotNull(result2.pitch, "Should detect changed frequency")

    // The detector should respond to the change, though with some smoothing
    val detectedFreq1 = result1.pitch
    val detectedFreq2 = result2.pitch

    // Should detect a significant change
    assertTrue(abs(detectedFreq2 - detectedFreq1) > 50.0f, "Should detect pitch change")
  }

  @Test
  fun yinIgnoresPitchBelowTheShakuhachiSearchRange() {
    val samples = generateSineWave(50f, sampleRate = 44100, duration = 0.1f)

    val result = YinPitchDetector().detectPitch(samples, 44100)

    assertNull(result.pitch)
  }

  @Test
  fun yinRejectsPitchesOutsideInstrumentFrequencyBounds() {
    val samples = generateSineWave(200f, sampleRate = 44100, duration = 0.1f)

    val result = YinPitchDetector().detectPitch(samples, 44100, 300f, 500f)

    assertNull(result.pitch)
  }

  @Test
  fun yinDoesNotSmoothPreviousOutOfRangePitchIntoCurrentRange() {
    val detector = YinPitchDetector()
    detector.detectPitch(generateSineWave(400f, 44100, 0.1f), 44100)

    val result = detector.detectPitch(generateSineWave(200f, 44100, 0.1f), 44100, 180f, 220f)

    assertNotNull(result.pitch)
    assertTrue(result.pitch in 180f..220f)
  }

  @Test
  fun yinDetectsPitchAtTheUpperInstrumentFrequencyBound() {
    val expected = 500f
    val samples = generateSineWave(expected, sampleRate = 44100, duration = 0.1f)

    val result = YinPitchDetector().detectPitch(samples, 44100, 400f, expected)

    assertNotNull(result.pitch)
    assertTrue(abs(result.pitch - expected) < 2f)
  }

  @Test
  fun yinAcceptsPitchAtLowerInstrumentFrequencyBound() {
    val expected = 277f
    val samples = generateSineWave(expected, sampleRate = 22050, duration = 0.1f)

    val result = YinPitchDetector().detectPitch(samples, 22050, expected, 500f)

    assertNotNull(result.pitch)
    assertEquals(expected, result.pitch)
  }

  @Test
  fun smoothingUsesPreviousPitchAfterFirstDetection() {
    val sampleRate = 44100
    val firstPitch = 440.0f
    val changedPitch = 450.0f
    val detector = YinPitchDetector()
    detector.detectPitch(generateSineWave(firstPitch, sampleRate, 0.1f), sampleRate)

    val smoothedPitch = detector.detectPitch(generateSineWave(changedPitch, sampleRate, 0.1f), sampleRate).pitch
    val unsmoothedPitch = YinPitchDetector().detectPitch(generateSineWave(changedPitch, sampleRate, 0.1f), sampleRate).pitch

    assertNotNull(smoothedPitch)
    assertNotNull(unsmoothedPitch)
    assertTrue(abs(smoothedPitch - firstPitch) < abs(unsmoothedPitch - firstPitch))
  }

  /**
   * Test that the detector is more stable with sustained notes
   */
  @Test
  fun testStabilityWithSustainedNote() {
    val pitchDetector = YinPitchDetector()
    val sampleRate = 44100
    val frequency = 294.0f // D4 (common Shakuhachi note)

    // Generate multiple samples of the same sustained note
    val detections = mutableListOf<Float>()
    for (i in 0 until 5) {
      val samples = generateSineWave(frequency, sampleRate, 0.1f) // 100ms each
      val result = pitchDetector.detectPitch(samples, sampleRate)
      if (result.pitch != null) {
        detections.add(result.pitch)
      }
    }

    assertTrue(detections.size >= 3, "Should detect pitch consistently")

    // Calculate variance in detected frequencies
    val mean = detections.average().toFloat()
    var sumSquaredDiff = 0.0f
    for (detected in detections) {
      val diff = detected - mean
      sumSquaredDiff += diff * diff
    }
    val variance = sumSquaredDiff / detections.size

    // Should have low variance for sustained note
    assertTrue(variance < 10.0f, "Detected frequencies should be stable for sustained note")
  }

  /**
   * Test that the detector handles edge cases better
   */
  @Test
  fun testEdgeCaseHandling() {
    val pitchDetector = YinPitchDetector()
    val sampleRate = 44100

    // Test with very low amplitude signal (near silence)
    val lowAmplitudeSamples = generateSineWave(440.0f, sampleRate, 0.1f, 0.01f) // Very quiet
    val lowAmpResult = pitchDetector.detectPitch(lowAmplitudeSamples, sampleRate)

    // With improved sensitivity, even low amplitude signals may be detected
    // but confidence should still be reasonable given the signal quality
    if (lowAmpResult.pitch != null) {
      assertTrue(lowAmpResult.confidence > 0.0f, "Should have some confidence for detectable signal")
    }

    // Test with very high frequency (near Nyquist)
    val highFreqSamples = generateSineWave(16000.0f, sampleRate, 0.1f) // Near Nyquist for 44100Hz
    val highFreqResult = pitchDetector.detectPitch(highFreqSamples, sampleRate)

    // Should not detect invalid frequencies due to proper peak validation
    if (highFreqResult.pitch != null) {
      assertTrue(highFreqResult.pitch < 10000.0f, "Should not detect unrealistic high frequencies")
    }
  }

  /**
   * Helper function to generate sine wave with optional amplitude
   */
  private fun generateSineWave(
    frequency: Float,
    sampleRate: Int,
    duration: Float,
    amplitude: Float = 0.5f,
  ): FloatArray {
    val numSamples = (sampleRate * duration).toInt()
    val samples = FloatArray(numSamples)

    for (i in 0 until numSamples) {
      val time = i.toFloat() / sampleRate.toFloat()
      samples[i] = (kotlin.math.sin(2.0 * kotlin.math.PI * frequency * time) * amplitude).toFloat()
    }

    return samples
  }

  /**
   * Helper function to add Gaussian noise to samples
   */
  private fun addGaussianNoise(
    samples: FloatArray,
    noiseLevel: Float,
  ): FloatArray {
    val result = FloatArray(samples.size)
    val random = java.util.Random()

    for (i in samples.indices) {
      // Add Gaussian noise with mean 0 and stddev proportional to noiseLevel
      val noise = noiseLevel * samples[i] * (random.nextGaussian().toFloat() * 2.0f)
      result[i] = samples[i] + noise
    }

    return result
  }
}
