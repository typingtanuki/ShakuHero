package com.shaku.hero.audio

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PerformanceTakeRecorderTest {
  @Test
  fun recorderBoundsDurationAndKeepsPlaybackOffset() {
    val recorder = PerformanceTakeRecorder("song", 8000, 4, 0.25f, maxDurationMs = 10L)
    assertTrue(recorder.add(FloatArray(40) { 0.5f }))
    assertFalse(recorder.add(FloatArray(100) { -0.5f }))

    val take = assertNotNull(recorder.finish())
    assertEquals(8000, take.sampleRate)
    assertEquals(4, take.startNoteIndex)
    assertEquals(0.25f, take.startNoteProgress)
    assertEquals(10L, take.durationMs)
    assertEquals(80, take.samples.size)
    assertNull(recorder.finish())
  }
}
