package com.shaku.hero.audio

import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull

class GoertzelSilenceTest {
  private val sampleRate = 44100
  private val durationSeconds = 0.1f // 100ms to match window size

  private fun generateSignal(
    frequency: Float,
    amplitude: Float = 0.6f,
  ): FloatArray {
    val numSamples = (sampleRate * durationSeconds).toInt()
    val samples = FloatArray(numSamples)

    for (i in 0 until numSamples) {
      val time = i.toFloat() / sampleRate.toFloat()
      val value = (sin(2.0 * PI * frequency * time) * amplitude).toFloat()
      samples[i] = value
    }

    return samples
  }

  @Test
  fun testNoteNotPersistedDuringSilence() {
    // Test that notes are not persisted when sound stops (silence)
    val detector = GoertzelNoteDetector(windowMs = 100, hopMs = 20, volumeThreshold = 50.0f)

    val expectedFrequency = 523.25f // C5

    // First, provide some samples with sound
    val soundSamples = generateSignal(expectedFrequency, 0.6f)

    // This should detect the note
    val result1 = detector.detectExpectedNote(soundSamples, sampleRate, expectedFrequency, 0.5f)
    assert(result1.isExpected) { "Should detect note with sound" }
    assert(result1.detectedFrequency != null) { "Should report detected frequency" }

    // Now provide silence (low volume)
    val silenceSamples = generateSignal(expectedFrequency, 0.001f) // Below threshold

    // This should NOT persist the last note due to our fix
    val result2 = detector.detectExpectedNote(silenceSamples, sampleRate, expectedFrequency, 0.5f)
    assertFalse(result2.isExpected, "Should not detect note during silence")
    assertNull(result2.detectedFrequency, "Should not report frequency during silence")
  }
}
