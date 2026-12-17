package com.shaku.hero.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class ResponsiveScreenLayoutTest {
  @OptIn(ExperimentalTestApi::class)
  @Test
  fun mainMenuActionsRemainReachableOnNarrowScreenWithLargeText() {
    runComposeUiTest {
      var playCount = 0
      var toolsCount = 0
      var settingsCount = 0
      setContent {
        MaterialTheme {
          CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 2f)) {
            Box(modifier = Modifier.size(width = 320.dp, height = 260.dp)) {
              mainMenuScreen(
                onNavigateToPlay = { playCount += 1 },
                onNavigateToTools = { toolsCount += 1 },
                onNavigateToSettings = { settingsCount += 1 },
              )
            }
          }
        }
      }

      onNodeWithText("Play").performScrollTo().performClick()
      onNodeWithText("Tools").performScrollTo().performClick()
      onNodeWithText("Settings").performScrollTo().performClick()
      assertEquals(1, playCount)
      assertEquals(1, toolsCount)
      assertEquals(1, settingsCount)
    }
  }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun settingsPanesStackAndPreviewCanBeScrolledIntoView() {
    runComposeUiTest {
      setContent {
        MaterialTheme {
          CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 2f)) {
            ResponsiveSettingsLayout(
              modifier = Modifier.size(width = 320.dp, height = 280.dp),
              settingsContent = { modifier ->
                Column(modifier) {
                  repeat(10) { index ->
                    Text("Setting $index", modifier = Modifier.height(48.dp))
                  }
                }
              },
              previewContent = { modifier ->
                Box(modifier.clickable {}) {
                  Text("Notation preview")
                }
              },
            )
          }
        }
      }

      onNodeWithText("Setting 0").assert(hasText("Setting 0"))
      onNodeWithText("Notation preview").performScrollTo().performClick()
    }
  }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun settingsPanesRemainUsableAtWideWidth() {
    runComposeUiTest {
      var previewClickCount = 0
      setContent {
        MaterialTheme {
          ResponsiveSettingsLayout(
            modifier = Modifier.size(width = 900.dp, height = 600.dp),
            settingsContent = { modifier ->
              Box(modifier.clickable {}) {
                Text("Settings pane")
              }
            },
            previewContent = { modifier ->
              Box(modifier.clickable { previewClickCount += 1 }) {
                Text("Preview pane")
              }
            },
          )
        }
      }

      onNodeWithText("Settings pane").assert(hasText("Settings pane"))
      onNodeWithText("Preview pane").performClick()
      assertEquals(1, previewClickCount)
    }
  }
}
