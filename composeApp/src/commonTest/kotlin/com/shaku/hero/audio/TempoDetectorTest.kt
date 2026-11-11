package com.shaku.hero.audio

import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TempoDetectorTest {
  @Test
  fun detectsTempoFromPeriodicToneBursts() {
    val sampleRate = 8000
    val beatSamples = sampleRate / 2
    val pulseSamples = sampleRate / 10
    val samples =
      FloatArray(sampleRate * 8) { index ->
        if (index % beatSamples < pulseSamples) {
          sin(2.0 * PI * 440.0 * index / sampleRate).toFloat()
        } else {
          0f
        }
      }

    val estimate = assertNotNull(TempoDetector.detect(samples, sampleRate))

    assertEquals(120, estimate.bpm)
    assertTrue(estimate.confidence > 0.7f)
  }

  @Test
  fun detectsTempoAtThePreferred80Bpm() {
    val sampleRate = 8000
    val beatSamples = sampleRate * 3 / 4
    val pulseSamples = sampleRate / 10
    val samples =
      FloatArray(sampleRate * 9) { index ->
        if (index % beatSamples < pulseSamples) {
          sin(2.0 * PI * 440.0 * index / sampleRate).toFloat()
        } else {
          0f
        }
      }

    val estimate = assertNotNull(TempoDetector.detect(samples, sampleRate))

    assertEquals(80, estimate.bpm)
  }

  @Test
  fun usesAccentedDownbeatsToResolveHalfTempoAmbiguity() {
    val sampleRate = 8000
    val subdivisionSamples = sampleRate / 2
    val pulseSamples = sampleRate / 10
    val samples =
      FloatArray(sampleRate * 12) { index ->
        val pulseIndex = index / subdivisionSamples
        val pulseOffset = index % subdivisionSamples
        if (pulseOffset < pulseSamples) {
          val amplitude = if (pulseIndex % 2 == 0) 0.8 else 0.2
          amplitude * sin(2.0 * PI * 440.0 * index / sampleRate)
        } else {
          0.0
        }.toFloat()
      }

    val estimate = assertNotNull(TempoDetector.detect(samples, sampleRate))

    assertEquals(60, estimate.bpm)
    assertTrue(estimate.confidence >= 0.2f)
  }

  @Test
  fun usesThreePulseAccentPatternToPreferAn80BpmBeat() {
    val sampleRate = 8000
    val subdivisionSamples = sampleRate / 4
    val pulseSamples = sampleRate / 10
    val samples =
      FloatArray(sampleRate * 12) { index ->
        val pulseIndex = index / subdivisionSamples
        val pulseOffset = index % subdivisionSamples
        if (pulseOffset < pulseSamples) {
          val amplitude = if (pulseIndex % 3 == 0) 0.8 else 0.2
          amplitude * sin(2.0 * PI * 440.0 * index / sampleRate)
        } else {
          0.0
        }.toFloat()
      }

    val estimate = assertNotNull(TempoDetector.detect(samples, sampleRate))

    assertEquals(80, estimate.bpm)
  }

  @Test
  fun streamingDetectionMatchesBatchDetection() {
    val sampleRate = 8000
    val beatSamples = sampleRate / 2
    val pulseSamples = sampleRate / 10
    val samples =
      FloatArray(sampleRate * 8) { index ->
        if (index % beatSamples < pulseSamples) {
          sin(2.0 * PI * 440.0 * index / sampleRate).toFloat()
        } else {
          0f
        }
      }
    val session = TempoDetector.newSession(sampleRate)
    session.addSamples(samples.copyOfRange(0, 12345))
    session.addSamples(samples.copyOfRange(12345, samples.size))

    assertEquals(TempoDetector.detect(samples, sampleRate), session.finish())
  }

  @Test
  fun fallsBackTo80BpmWhenConfidenceIsLow() {
    assertEquals(80, TempoDetector.bpmOrDefault(null))
    assertEquals(80, TempoDetector.bpmOrDefault(TempoEstimate(120, 0.19f)))
    assertEquals(120, TempoDetector.bpmOrDefault(TempoEstimate(120, 0.2f)))
  }

  @Test
  fun returnsNoTempoForSilence() {
    assertNull(TempoDetector.detect(FloatArray(8000 * 4), 8000))
  }
}
