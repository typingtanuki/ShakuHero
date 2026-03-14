package com.shaku.hero.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.TonePlayerFactory
import com.shaku.hero.ui.BackHandler
import com.shaku.hero.ui.components.heroSettingsSection
import com.shaku.hero.ui.components.songPlaybackSection
import com.shaku.hero.ui.components.songProgressBar
import com.shaku.hero.ui.components.songSelectionSection
import com.shaku.hero.viewmodel.HeroViewModel

/**
 * Hero screen with song selection and playback
 */
@Composable
fun heroScreen(
  onBack: () -> Unit,
  audioCapture: AudioCapture,
  viewModel: HeroViewModel = remember { HeroViewModel(audioCapture, TonePlayerFactory.create()) },
) {
  val uiState by viewModel.uiState.collectAsState()
  val clipboardManager = LocalClipboardManager.current

  // Handle back gesture specifically for Hero screen internal state
  BackHandler(enabled = true) {
    if (uiState.showSongPlayback) {
      viewModel.backToSelection()
    } else {
      onBack()
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      viewModel.cleanup()
    }
  }

  Column(
    modifier = Modifier.fillMaxSize(),
  ) {
    // TOP ROW: User Settings
    heroSettingsSection(
      selectedLength = uiState.selectedLength,
      bpm = uiState.bpm,
      notationStyle = uiState.notationStyle,
      cardStyle = uiState.cardStyle,
      showNotationSelector = !uiState.showSongSelection,
      isCompact = !uiState.showSongSelection,
      selectedSong = uiState.selectedSong,
      onLengthChanged = { length ->
        viewModel.setLength(length)
      },
      onBpmChanged = { bpm ->
        viewModel.setBpm(bpm)
      },
      onNotationStyleChanged = { style ->
        viewModel.setNotationStyle(style)
      },
      onCardStyleChanged = { style ->
        viewModel.setCardStyle(style)
      },
    )

    androidx.compose.foundation.layout.Box(
      modifier = Modifier.weight(1f),
    ) {
      when {
        uiState.showSongSelection -> {
          songSelectionSection(
            uiState = uiState,
            onSongSelected = { song ->
              viewModel.selectSong(song)
            },
            onFiltersChanged = { filters ->
              viewModel.setMeriFilter(filters.enableMeriFilter)
              viewModel.setDaiMeriFilter(filters.enableDaiMeriFilter)
              viewModel.setKanFilter(filters.enableKanFilter)
              viewModel.setDaiKanFilter(filters.enableDaiKanFilter)
            },
            onSearchQueryChanged = { viewModel.setSearchQuery(it) },
            onTabSelected = { viewModel.setSongSelectionTab(it) },
            onSongStringInputChanged = { viewModel.setSongStringInput(it) },
            onImportSongString = { viewModel.importSongString() },
            onImportMidiFile = { viewModel.importMidiFile(it) },
            onClearError = { viewModel.clearError() },
          )
        }

        uiState.showSongPlayback && uiState.selectedSong != null -> {
          songPlaybackSection(
            uiState = uiState,
            onBackToSelection = {
              viewModel.backToSelection()
            },
            onPlayPause = {
              if (uiState.isPlaying) {
                viewModel.pausePlaying()
              } else {
                viewModel.playSongByMachine()
              }
            },
            onStop = {
              viewModel.stopPlaying()
            },
            onToggleMicrophone = {
              viewModel.toggleMicrophone()
            },
            onNoteClick = { index ->
              viewModel.onNoteClicked(index)
            },
            onCopySong = {
              val songString = viewModel.getSongNotationString()
              clipboardManager.setText(AnnotatedString(songString))
            },
          )
        }
      }
    }

    if (uiState.showSongPlayback && uiState.selectedSong != null) {
      songProgressBar(
        currentNoteIndex = uiState.currentNoteIndex,
        totalNotes = uiState.totalNotes,
      )
    }
  }
}
