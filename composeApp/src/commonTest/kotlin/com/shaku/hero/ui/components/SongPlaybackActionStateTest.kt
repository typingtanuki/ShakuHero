package com.shaku.hero.ui.components

import androidx.compose.material.MaterialTheme
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.SongSource
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import com.shaku.hero.viewmodel.HeroUiState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SongPlaybackActionStateTest {
  @Test
  fun pauseActionRemainsAvailableDuringCountdown() {
    assertTrue(HeroUiState(countdownSeconds = 3).shouldShowPauseAction)
    assertTrue(HeroUiState(isPlaying = true).shouldShowPauseAction)
    assertFalse(HeroUiState().shouldShowPauseAction)
  }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun playbackSaveActionExplainsThatAudioDraftIsSeparate() =
    runComposeUiTest {
      val song =
        ShakuhachiSong(
          id = "reviewed_audio",
          title = "Imported audio review",
          notes =
            listOf(
              ShakuhachiNoteWithRegister(
                note = ShakuhachiNote.RO,
                register = ShakuhachiRegister.OTSU,
                noteDuration = 4,
              ),
            ),
          source = SongSource.IMPORTED,
        )
      var savedTitle: String? = null
      var losslessCopyRequested = false
      setContent {
        MaterialTheme {
          SongPlaybackSection(
            uiState = HeroUiState(selectedSong = song, songNotes = song.notes, totalNotes = song.notes.size),
            onBackToSelection = {},
            onPlayPause = {},
            onStop = {},
            onToggleMicrophone = {},
            onNoteClick = {},
            onSetLoopStart = {},
            onSetLoopEnd = {},
            onClearLoop = {},
            showLoopControls = false,
            showPerformanceTakeControls = false,
            onCopySong = {},
            onCopyLosslessSong = { losslessCopyRequested = true },
            onShareSong = {},
            onSaveSong = { title -> savedTitle = title },
            onClearError = {},
            showMicrophoneControl = false,
          )
        }
      }

      onNodeWithContentDescription("Song actions").performClick()
      onNodeWithText("Copy lossless song").performClick()
      assertTrue(losslessCopyRequested)
      onNodeWithContentDescription("Song actions").performClick()
      onNodeWithText("Save song to library").performClick()
      onNodeWithText("does not save the original audio", substring = true).assertExists()
      onNodeWithText("Song title").assertExists()
      onNodeWithText("Save song").performClick()

      assertEquals(song.title, savedTitle)
    }
}
