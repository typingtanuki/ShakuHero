package com.shaku.hero.ui.screens

import androidx.compose.material.MaterialTheme
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test

class ToolsScreenTest {
  @OptIn(ExperimentalTestApi::class)
  @Test
  fun toolsScreenKeepsTunerAndImportWithoutAnnotationTool() =
    runComposeUiTest {
      setContent {
        MaterialTheme {
          ToolsScreen(
            onBack = {},
            onOpenTuner = {},
            onOpenImport = {},
          )
        }
      }

      onNodeWithText("Tuner").assertExists()
      onNodeWithText("Import song").assertExists()
      onNodeWithText("Annotation").assertDoesNotExist()
    }
}
