package com.shaku.hero.audio

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ExpectedPitchRangeTest {
  @Test
  fun calibratedFrequencyRangeAcceptsItsMeasuredPitchAndRejectsOutsidePitch() {
    val sampleRate = 44100
    val expected = 440f
    val low = expected * 2.0.pow(-55.0 / 1200.0).toFloat()
    val high = expected * 2.0.pow(55.0 / 1200.0).toFloat()
    val detector = GoertzelNoteDetector(windowMs = 100, hopMs = 20)

    val inside = detector.detectExpectedNote(signal(450f, sampleRate), sampleRate, expected, 0.8f, low..high)
    assertTrue(inside.isExpected)

    detector.reset()
    val outside = detector.detectExpectedNote(signal(470f, sampleRate), sampleRate, expected, 0.8f, low..high)
    assertFalse(outside.isExpected)
  }

  private fun signal(
    frequency: Float,
    sampleRate: Int,
  ): FloatArray {
    val samples = FloatArray(sampleRate / 10)
    for (index in samples.indices) {
      samples[index] = (sin(2.0 * PI * frequency * index / sampleRate) * 0.6).toFloat()
    }
    return samples
  }
}
