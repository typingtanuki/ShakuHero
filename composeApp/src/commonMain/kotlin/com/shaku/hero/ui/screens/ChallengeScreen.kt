package com.shaku.hero.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.AlertDialog
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shaku.hero.data.MidiExportService
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.ui.BackHandler
import com.shaku.hero.ui.components.ChallengeProgressBar
import com.shaku.hero.ui.components.HeroSettingsPopup
import com.shaku.hero.ui.components.PageHeader
import com.shaku.hero.ui.components.SongPlaybackSection
import com.shaku.hero.ui.components.SongProgressBar
import com.shaku.hero.ui.components.permissionDialog
import com.shaku.hero.ui.components.songSelectionSection
import com.shaku.hero.ui.toClipEntry
import com.shaku.hero.viewmodel.ChallengeViewModel
import com.shaku.hero.viewmodel.averageAccuracyPercent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * Challenge screen with song selection and playback using Dynamic layout
 */
@Composable
fun ChallengeScreen(
  onBack: () -> Unit,
  onRequestMicrophonePermission: () -> Unit = {},
  initialSong: ShakuhachiSong? = null,
  viewModel: ChallengeViewModel = koinViewModel<ChallengeViewModel>(),
) {
  val uiState by viewModel.uiState.collectAsState()
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()
  val midiExportService = koinInject<MidiExportService>()
  var midiExportError by remember { mutableStateOf<String?>(null) }
  LaunchedEffect(initialSong?.id) {
    initialSong?.let(viewModel::selectSong)
  }

  if (uiState.showPermissionDialog) {
    permissionDialog(
      onRequestPermission = {
        viewModel.clearPermissionDialog()
        onRequestMicrophonePermission()
      },
      onDismiss = viewModel::clearPermissionDialog,
    )
  }

  // Handle back gesture
  BackHandler(enabled = true) {
    when {
      uiState.showSongPlayback -> viewModel.backToSelection()
      else -> onBack()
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
      PageHeader(
        title = "Challenge Mode",
        onBack = onBack,
        backDescription = "Back to mode selection",
        actions = {
          HeroSettingsPopup(
            uiState = uiState,
            showNotationSelector = false,
            onLengthChanged = viewModel::setLength,
            onBpmChanged = viewModel::setBpm,
            onNotationChanged = viewModel::setNotation,
            onUseCustomRange = viewModel::useCustomRange,
            showTimeSignatureMarker = uiState.showTimeSignatures,
            onShowSilentBeatMarkersChanged = viewModel::setShowSilentBeatMarkers,
          )
        },
      )
    }

    Box(
      modifier = Modifier.weight(1f),
    ) {
      when {
        uiState.showSongSelection -> {
          songSelectionSection(
            uiState = uiState,
            onSongSelected = viewModel::selectSong,
            onDeleteSavedSong = viewModel::deleteSavedSong,
            onFiltersChanged = { filters ->
              viewModel.setMeriFilter(filters.enableMeriFilter)
              viewModel.setDaiMeriFilter(filters.enableDaiMeriFilter)
              viewModel.setKanFilter(filters.enableKanFilter)
              viewModel.setDaiKanFilter(filters.enableDaiKanFilter)
            },
            onSearchQueryChanged = viewModel::setSearchQuery,
            onClearError = viewModel::clearError,
          )
        }

        uiState.showSongPlayback && uiState.selectedSong != null -> {
          SongPlaybackSection(
            uiState = uiState,
            onBackToSelection = { viewModel.backToSelection() },
            onPlayPause = {
              if (uiState.isPlaying || uiState.countdownSeconds > 0) {
                viewModel.pausePlaying()
              } else {
                viewModel.playSongByMachine()
              }
            },
            onStop = { viewModel.stopPlaying() },
            onToggleMicrophone = { viewModel.toggleMicrophone() },
            onNoteClick = { viewModel.onNoteClicked(it) },
            onSetLoopStart = {},
            onSetLoopEnd = {},
            onClearLoop = {},
            showLoopControls = false,
            settingsContent = {
              HeroSettingsPopup(
                uiState = uiState,
                showNotationSelector = false,
                onLengthChanged = viewModel::setLength,
                onBpmChanged = viewModel::setBpm,
                onNotationChanged = viewModel::setNotation,
                onUseCustomRange = viewModel::useCustomRange,
                showTimeSignatureMarker = uiState.showTimeSignatures,
                showSongToneStyle = true,
                onSongToneStyleChanged = viewModel::setSongToneStyle,
                onShowSilentBeatMarkersChanged = viewModel::setShowSilentBeatMarkers,
              )
            },
            onCopySong = {
              val songString = viewModel.getSongNotationString()
              scope.launch {
                clipboard.setClipEntry(songString.toClipEntry())
              }
            },
            onShareSong = viewModel::shareSelectedSong,
            onExportMidi = {
              uiState.selectedSong?.let { selectedSong ->
                scope.launch {
                  midiExportError = null
                  try {
                    midiExportService.exportSong(selectedSong, uiState.bpm.toFloat())
                  } catch (exception: CancellationException) {
                    throw exception
                  } catch (exception: Exception) {
                    midiExportError = exception.message ?: "Could not save the MIDI file."
                  }
                }
              }
            },
            onClearError = viewModel::clearError,
          )

          if (uiState.countdownSeconds > 0) {
            Box(
              modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = uiState.countdownSeconds.toString(),
                style =
                  MaterialTheme.typography.h1.copy(
                    color = Color.White,
                    fontSize = 120.sp,
                    fontWeight = FontWeight.Bold,
                  ),
              )
            }
          }
        }
      }
    }

    if (uiState.showSongPlayback && uiState.selectedSong != null) {
      SongProgressBar(
        currentNoteIndex = uiState.currentNoteIndex,
        totalNotes = uiState.totalNotes,
      )
      ChallengeProgressBar(
        noteAccuracy = uiState.noteAccuracy,
        totalNotes = uiState.totalNotes,
        currentNoteIndex = uiState.currentNoteIndex,
      )
      val totalScorableNotes = uiState.songNotes.count { it.note != ShakuhachiNote.PHRASE_END }
      val averageAccuracy = averageAccuracyPercent(uiState.noteAccuracy.values)
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text("Completed ${uiState.noteAccuracy.size}/$totalScorableNotes")
        Text(averageAccuracy?.let { "Accuracy $it%" } ?: "Accuracy —")
      }
    }
  }
  midiExportError?.let { errorMessage ->
    AlertDialog(
      onDismissRequest = { midiExportError = null },
      title = { Text("MIDI export failed") },
      text = { Text(errorMessage) },
      confirmButton = {
        TextButton(onClick = { midiExportError = null }) {
          Text("OK")
        }
      },
    )
  }
}
