package com.shaku.hero.ui.components

import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.shaku.hero.data.MidiNoteSimplificationMode
import com.shaku.hero.data.MidiPitchFitMode
import com.shaku.hero.data.MidiTrackCandidate
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.SongSource
import com.shaku.hero.viewmodel.HeroUiState
import kotlin.test.Test
import kotlin.test.assertEquals

class SongImportSectionTest {
  @OptIn(ExperimentalTestApi::class)
  @Test
  fun fileImportRanksCandidatesAndOffersPreviewAndSelection() =
    runComposeUiTest {
      val uiState =
        mutableStateOf(
          HeroUiState(
            isImportingFile = true,
            importedFileName = "duet.mid",
          ),
        )
      val firstCandidate =
        importedTrack(
          "track-1",
          "Track 2 · Shakuhachi",
          0,
          "Preferred instrument family: Shakuhachi",
        )
      val secondCandidate =
        importedTrack(
          "track-2",
          "Track 2 · Flute - Lead · Channel 1",
          3,
          "Lower instrument priority",
        )
      val previewedCandidate = mutableStateOf<MidiTrackCandidate?>(null)
      val selectedSong = mutableStateOf<ShakuhachiSong?>(null)
      val simplificationModes = mutableListOf<MidiNoteSimplificationMode>()
      val pitchFitModes = mutableListOf<MidiPitchFitMode>()

      setContent {
        MaterialTheme {
          songImportSection(
            uiState = uiState.value,
            previewState = HeroUiState(),
            previewError = null,
            errorTitle = null,
            errorMessage = null,
            onSongSelected = { song -> selectedSong.value = song },
            onSongStringInputChanged = {},
            onImportSongString = {},
            onImportFile = { _, _ -> },
            onPreviewMidiTrack = { candidate ->
              previewedCandidate.value = candidate
              uiState.value =
                uiState.value.copy(
                  previewingMidiTrackId =
                    if (uiState.value.previewingMidiTrackId == candidate.song.id) {
                      null
                    } else {
                      candidate.song.id
                    },
                )
            },
            onLengthChanged = {},
            onLengthModeChanged = {},
            onMidiNoteSimplificationModeChanged = { mode -> simplificationModes.add(mode) },
            onMidiPitchFitModeChanged = { mode -> pitchFitModes.add(mode) },
            onUseCustomRange = {},
            onClearError = {},
          )
        }
      }

      onNodeWithText("File").performClick()
      onNodeWithText("Importing duet.mid…").assertExists()
      onNodeWithText("Preserve repeated attacks").performClick()
      onNodeWithText("Merge touching repeated notes").performClick()
      onNodeWithText("Best fit across flute lengths").performClick()
      onNodeWithText("Use selected Shakuhachi Length").performClick()
      runOnIdle {
        assertEquals(listOf(MidiNoteSimplificationMode.MERGE_TOUCHING_REATTACKS), simplificationModes)
        assertEquals(listOf(MidiPitchFitMode.SELECTED_LENGTH), pitchFitModes)
      }

      runOnIdle {
        uiState.value =
          uiState.value.copy(
            isImportingFile = false,
            importedMidiTracks = listOf(firstCandidate, secondCandidate),
          )
      }

      onNodeWithText("Source file: duet.mid").assertExists()
      onNodeWithText("Recommended").assertExists()
      onNodeWithText(firstCandidate.recommendationReason).assertExists()
      onNodeWithText("Use track 1").assertExists()
      onNodeWithText("Preview track 1").performClick()
      runOnIdle { assertEquals(firstCandidate, previewedCandidate.value) }
      onNodeWithText("Stop preview").performClick()
      runOnIdle { assertEquals(null, uiState.value.previewingMidiTrackId) }
      onNodeWithText("Use track 1").performClick()
      runOnIdle { assertEquals(firstCandidate.song, selectedSong.value) }
    }

  private fun importedTrack(
    id: String,
    versionLabel: String,
    instrumentPreferenceRank: Int,
    recommendationReason: String,
  ): MidiTrackCandidate {
    val song =
      ShakuhachiSong(
        id = id,
        title = "Same title",
        notes = emptyList(),
        versionLabel = versionLabel,
        source = SongSource.IMPORTED,
      )
    return MidiTrackCandidate(song, instrumentPreferenceRank, 0, recommendationReason)
  }
}
