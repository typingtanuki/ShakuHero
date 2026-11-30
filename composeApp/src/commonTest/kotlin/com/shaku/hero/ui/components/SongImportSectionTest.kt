package com.shaku.hero.ui.components

import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.SongSource
import com.shaku.hero.viewmodel.HeroUiState
import kotlin.test.Test

class SongImportSectionTest {
  @OptIn(ExperimentalTestApi::class)
  @Test
  fun fileImportShowsProgressAndDistinguishesSameTitleTracks() =
    runComposeUiTest {
      val uiState =
        mutableStateOf(
          HeroUiState(
            isImportingFile = true,
            importedFileName = "duet.mid",
          ),
        )

      setContent {
        MaterialTheme {
          songImportSection(
            uiState = uiState.value,
            previewState = HeroUiState(),
            previewError = null,
            errorTitle = null,
            errorMessage = null,
            onSongSelected = {},
            onSongStringInputChanged = {},
            onImportSongString = {},
            onImportFile = { _, _ -> },
            onLengthChanged = {},
            onLengthModeChanged = {},
            onUseCustomRange = {},
            onClearError = {},
          )
        }
      }

      onNodeWithText("File").performClick()
      onNodeWithText("Importing duet.mid…").assertExists()

      runOnIdle {
        uiState.value =
          uiState.value.copy(
            isImportingFile = false,
            importedMidiTracks =
              listOf(
                importedTrack("Track 2 · Flute - Lead · Channel 1"),
                importedTrack("Track 2 · Piccolo - Harmony · Channel 2"),
              ),
          )
      }

      onNodeWithText("Source file: duet.mid").assertExists()
      onNodeWithText("Same title — Track 2 · Flute - Lead · Channel 1").assertExists()
      onNodeWithText("Same title — Track 2 · Piccolo - Harmony · Channel 2").assertExists()
    }

  private fun importedTrack(versionLabel: String) =
    ShakuhachiSong(
      id = versionLabel,
      title = "Same title",
      notes = emptyList(),
      versionLabel = versionLabel,
      source = SongSource.IMPORTED,
    )
}
