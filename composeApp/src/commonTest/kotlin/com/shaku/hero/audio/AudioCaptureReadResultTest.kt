package com.shaku.hero.audio

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AudioCaptureReadResultTest {
  @Test
  fun negativeReadResultSetsErrorAndReleasesCapture() {
    var state = AudioCapture.CaptureState.CAPTURING
    var resourcesReleased = false

    val shouldStop =
      handleAudioReadFailure(-1) {
        state = AudioCapture.CaptureState.ERROR
        resourcesReleased = true
      }

    assertTrue(shouldStop)
    assertEquals(AudioCapture.CaptureState.ERROR, state)
    assertTrue(resourcesReleased)
  }

  @Test
  fun zeroAndPositiveReadsKeepCaptureRunning() {
    assertFalse(handleAudioReadFailure(0) {})
    assertFalse(handleAudioReadFailure(1) {})
  }
}
