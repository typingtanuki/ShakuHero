package com.shaku.hero.ui.components

import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SharedDialogComponentsTest {
  @OptIn(ExperimentalTestApi::class)
  @Test
  fun countdownOverlayDisplaysTheCurrentCount() {
    runComposeUiTest {
      setContent {
        MaterialTheme {
          CountdownOverlay(seconds = 3)
        }
      }

      onNodeWithText("3").assert(hasText("3"))
    }
  }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun tozanCalibrationKeepsItsSelectorsAndActions() {
    runComposeUiTest {
      var captureCount = 0
      var clearCount = 0
      var closeCount = 0
      setContent {
        MaterialTheme {
          PitchCalibrationDialog(
            title = "Tozan pitch calibration",
            description = "Choose a base note and modifier.",
            savedTargetRange = PitchCalibrationRangeSummary(12.8f, -3.4f, 25.9f),
            message = "Capture ready",
            isCaptureActive = false,
            isListening = false,
            onCaptureTarget = { captureCount += 1 },
            onClearTarget = { clearCount += 1 },
            onClose = { closeCount += 1 },
          ) {
            Text("Tozan base note")
            Text("Tozan modifier")
            Text("Tozan register")
          }
        }
      }

      onNodeWithText("Tozan base note").assert(hasText("Tozan base note"))
      onNodeWithText("Tozan modifier").assert(hasText("Tozan modifier"))
      onNodeWithText("Tozan register").assert(hasText("Tozan register"))
      onNodeWithText("Saved: center 12¢, range -3–25¢").assert(hasText("Saved: center 12¢, range -3–25¢"))
      onNodeWithText("Capture ready").assert(hasText("Capture ready"))
      onNodeWithText("Capture target").performClick()
      onNodeWithText("Clear").performClick()
      onNodeWithText("Close").performClick()
      assertEquals(1, captureCount)
      assertEquals(1, clearCount)
      assertEquals(1, closeCount)
    }
  }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun kskCalibrationKeepsItsSelectorsAndListeningState() {
    runComposeUiTest {
      var captureCount = 0
      var closeCount = 0
      setContent {
        MaterialTheme {
          PitchCalibrationDialog(
            title = "KSK meri pitch calibration",
            description = "Choose a KSK note.",
            savedTargetRange = null,
            message = "",
            isCaptureActive = true,
            isListening = true,
            onCaptureTarget = { captureCount += 1 },
            onClearTarget = null,
            onClose = { closeCount += 1 },
          ) {
            Text("KSK note")
            Text("Otsu register")
          }
        }
      }

      onNodeWithText("KSK note").assert(hasText("KSK note"))
      onNodeWithText("Otsu register").assert(hasText("Otsu register"))
      onNodeWithText("Listening...").assert(hasText("Listening..."))
      onAllNodesWithText("Clear").assertCountEquals(0)
      onNodeWithText("Close").performClick()
      assertEquals(0, captureCount)
      assertEquals(1, closeCount)
    }
  }
}
