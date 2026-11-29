package com.shaku.hero.viewmodel

import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.PitchDetector
import com.shaku.hero.data.InMemoryAppPreferences
import com.shaku.hero.ui.screens.tunerScreen
import kotlin.test.Test
import kotlin.test.assertEquals

class TunerViewModelLifecycleTest {
  @OptIn(ExperimentalTestApi::class)
  @Test
  fun tunerScreenDisposalKeepsViewModelAbleToRestartCapture() =
    runComposeUiTest {
      val audioCapture = FakeAudioCapture()
      val viewModel = TunerViewModel(audioCapture, SilentPitchDetector(), InMemoryAppPreferences())
      var showTuner by mutableStateOf(true)
      try {
        setContent {
          MaterialTheme {
            if (showTuner) tunerScreen(onBack = {}, viewModel = viewModel)
          }
        }

        viewModel.startTuning()
        waitUntil(timeoutMillis = 5000) {
          audioCapture.startCount == 1 && viewModel.uiState.value.isListening
        }

        runOnIdle { showTuner = false }
        waitUntil(timeoutMillis = 5000) {
          audioCapture.captureState.value == AudioCapture.CaptureState.IDLE && !viewModel.uiState.value.isListening
        }
        assertEquals(0, audioCapture.releaseCount)

        runOnIdle { showTuner = true }
        viewModel.startTuning()
        waitUntil(timeoutMillis = 5000) {
          audioCapture.startCount == 2 && viewModel.uiState.value.isListening
        }
        assertEquals(0, audioCapture.releaseCount)
      } finally {
        viewModel.cleanup()
      }
    }
}

private class SilentPitchDetector : PitchDetector {
  override fun detectPitch(
    samples: FloatArray,
    sampleRate: Int,
  ) = PitchDetector.PitchResult(pitch = null, confidence = 0f, timestamp = 0L)

  override fun reset() = Unit
}
