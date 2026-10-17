package com.shaku.hero.audio

import kotlin.test.Test
import kotlin.test.assertTrue

class DetectorTimestampTest {
  @Test
  fun yinTimestampIsMonotonicAcrossCalls() {
    val detector = YinPitchDetector()
    val samples = FloatArray(128)

    val first = detector.detectPitch(samples, 44100).timestamp
    val second = detector.detectPitch(samples, 44100).timestamp

    assertTrue(second >= first)
  }

  @Test
  fun expectedNoteTimestampIsMonotonicIncludingReusedDecision() {
    val detector = GoertzelNoteDetector(windowMs = 45, hopMs = 10)
    val samples = FloatArray(4410) { 0.2f }

    val first = detector.detectExpectedNote(samples, 44100, 440f, 0.8f).timestamp
    val second = detector.detectExpectedNote(floatArrayOf(0.2f), 44100, 440f, 0.8f).timestamp

    assertTrue(second >= first)
  }
}
