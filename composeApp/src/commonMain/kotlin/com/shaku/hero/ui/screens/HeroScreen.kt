package com.shaku.hero.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shaku.hero.ui.BackHandler
import com.shaku.hero.ui.components.heroSettingsSection
import com.shaku.hero.ui.components.songPlaybackSection
import com.shaku.hero.ui.components.songProgressBar
import com.shaku.hero.ui.components.songSelectionSection
import com.shaku.hero.ui.toClipEntry
import com.shaku.hero.viewmodel.HeroViewModel
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

/**
 * Hero screen with song selection and playback
 */
@Composable
fun HeroScreen(
  onBack: () -> Unit,
  viewModel: HeroViewModel = koinViewModel<HeroViewModel>(),
) {
  val uiState by viewModel.uiState.collectAsState()
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()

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
    if (uiState.showSongSelection) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(8.dp),
      ) {
        IconButton(onClick = onBack) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Main Menu")
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          "Hero Mode",
          style = MaterialTheme.typography.h5.copy(fontWeight = FontWeight.Bold),
        )
      }
    }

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
            onNoteClick = { index: Int ->
              viewModel.onNoteClicked(index)
            },
            onCopySong = {
              val songString = viewModel.getSongNotationString()
              scope.launch {
                clipboard.setClipEntry(songString.toClipEntry())
              }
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
