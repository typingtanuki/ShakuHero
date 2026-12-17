package com.shaku.hero.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals

class LabeledToggleRowTest {
  @OptIn(ExperimentalTestApi::class)
  @Test
  fun checkboxLabelSupportsPointerAndKeyboardWithoutDoubleToggle() {
    runComposeUiTest {
      var checked by mutableStateOf(false)
      var changeCount = 0
      setContent {
        LabeledCheckboxRow(
          label = "Completed",
          checked = checked,
          onCheckedChange = { value ->
            checked = value
            changeCount += 1
          },
        )
      }

      val target = onNodeWithText("Completed")
      target.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox) and hasClickAction())
      target.assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off))
      onNodeWithText("Completed", useUnmergedTree = true).performTouchInput { click(center) }
      target.assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
      assertEquals(1, changeCount)

      target.performKeyInput { pressKey(Key.Spacebar) }
      target.assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off))
      assertEquals(2, changeCount)
    }
  }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun switchLabelIsOneAccessibleToggleTarget() {
    runComposeUiTest {
      var checked by mutableStateOf(false)
      var changeCount = 0
      setContent {
        LabeledSwitchRow(
          label = "Show silent beat markers",
          checked = checked,
          onCheckedChange = { value ->
            checked = value
            changeCount += 1
          },
        )
      }

      val target = onNodeWithText("Show silent beat markers")
      target.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch) and hasClickAction())
      target.assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off))
      onNodeWithText("Show silent beat markers", useUnmergedTree = true).performTouchInput { click(center) }
      target.assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
      assertEquals(1, changeCount)
    }
  }
}
