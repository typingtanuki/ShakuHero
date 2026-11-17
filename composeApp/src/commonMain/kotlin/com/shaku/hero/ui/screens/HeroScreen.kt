package com.shaku.hero.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.AlertDialog
import androidx.compose.material.Button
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
import com.shaku.hero.data.NotationImageExportService
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.ui.BackHandler
import com.shaku.hero.ui.PlayMode
import com.shaku.hero.ui.components.HeroSettingsPopup
import com.shaku.hero.ui.components.NotationImageExportDialog
import com.shaku.hero.ui.components.PageHeader
import com.shaku.hero.ui.components.SongPlaybackSection
import com.shaku.hero.ui.components.SongProgressBar
import com.shaku.hero.ui.components.permissionDialog
import com.shaku.hero.ui.components.songSelectionSection
import com.shaku.hero.ui.toClipEntry
import com.shaku.hero.viewmodel.HeroViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * Hero screen with song selection and playback
 */
@Composable
fun HeroScreen(
  onBack: () -> Unit,
  mode: PlayMode,
  onRequestMicrophonePermission: () -> Unit = {},
  initialSong: ShakuhachiSong? = null,
  viewModel: HeroViewModel = koinViewModel<HeroViewModel>(),
) {
  val uiState by viewModel.uiState.collectAsState()
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()
  val notationImageExportService = koinInject<NotationImageExportService>()
  val midiExportService = koinInject<MidiExportService>()
  var showNotationImageExport by remember { mutableStateOf(false) }
  var midiExportError by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(mode) {
    viewModel.setPieceLearningMode(mode == PlayMode.TRAINING)
  }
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

  // Handle back gesture specifically for Hero screen internal state
  BackHandler(enabled = true) {
    when {
      uiState.showNotationEditor -> viewModel.closeNotationEditor()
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
        title = mode.title,
        onBack = onBack,
        backDescription = "Back to mode selection",
        actions = {
          HeroSettingsPopup(
            uiState = uiState,
            showNotationSelector = true,
            onLengthChanged = viewModel::setLength,
            onBpmChanged = viewModel::setBpm,
            onNotationChanged = viewModel::setNotation,
            onUseCustomRange = viewModel::useCustomRange,
            onShowSilentBeatMarkersChanged = viewModel::setShowSilentBeatMarkers,
          )
        },
      )
    }

    Box(
      modifier = Modifier.weight(1f),
    ) {
      when {
        uiState.showNotationEditor -> {
          val previewState =
            uiState.copy(
              songNotes = uiState.notationPreviewNotes,
              selectedSong = uiState.selectedSong?.copy(notes = uiState.notationPreviewNotes, kinkoScoreTiming = null),
              currentNoteIndex = 0,
              playbackNoteIndex = 0,
              totalNotes = uiState.notationPreviewNotes.size,
            )
          NotationEditorScreen(
            uiState = previewState,
            notationText = uiState.songStringInput,
            errorMessage = uiState.notationEditorError,
            onNotationTextChanged = viewModel::setSongStringInput,
            reviewNoteNumbers = uiState.transcriptionReviewNoteNumbers,
            transcriptionLengthWarning = uiState.transcriptionLengthWarning,
            onBack = viewModel::closeNotationEditor,
            onUseNotation = viewModel::useNotationEditorSong,
          )
        }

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
          Column {
            SongPlaybackSection(
              uiState = uiState,
              onBackToSelection = {
                viewModel.backToSelection()
              },
              onPlayPause = {
                if (uiState.isPlaying || uiState.countdownSeconds > 0) {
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
              onSetLoopStart = viewModel::setLoopStart,
              onSetLoopEnd = viewModel::setLoopEnd,
              onSetLoopStartAt = viewModel::setLoopStartAt,
              onSetLoopEndAt = viewModel::setLoopEndAt,
              showLoopControls = mode == PlayMode.TRAINING,
              showPerformanceTakeControls = mode == PlayMode.TRAINING,
              showMicrophoneControl = mode != PlayMode.LISTEN,
              onClearLoop = viewModel::clearLoop,
              settingsContent = {
                HeroSettingsPopup(
                  uiState = uiState,
                  showNotationSelector = true,
                  onLengthChanged = viewModel::setLength,
                  onBpmChanged = viewModel::setBpm,
                  onNotationChanged = viewModel::setNotation,
                  onUseCustomRange = viewModel::useCustomRange,
                  showSongToneStyle = true,
                  onSongToneStyleChanged = viewModel::setSongToneStyle,
                  onShowSilentBeatMarkersChanged = viewModel::setShowSilentBeatMarkers,
                )
              },
              toolbarContent = {
                if (mode == PlayMode.TRAINING && uiState.isPieceLearningMode) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Button(onClick = viewModel::setPieceLearningStartAtCurrentNote) {
                      Text("Use selected note (${uiState.currentNoteIndex + 1})")
                    }
                  }
                }
              },
              onCopySong = {
                val songString = viewModel.getSongNotationString()
                scope.launch {
                  clipboard.setClipEntry(songString.toClipEntry())
                }
              },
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
              onShareSong = viewModel::shareSelectedSong,
              onExportNotationImage = { showNotationImageExport = true },
              onClearError = viewModel::clearError,
              onTogglePerformanceTakeControls = viewModel::togglePerformanceTakeControls,
              onStartPerformanceTake = viewModel::startPerformanceTake,
              onStopPerformanceTake = viewModel::stopPerformanceTake,
              onReplayPerformanceTake = viewModel::replayPerformanceTake,
              onDeletePerformanceTake = viewModel::deletePerformanceTake,
              onPerformanceTakeMixChanged = viewModel::setPerformanceTakeMix,
            )
          }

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
    }
  }
  uiState.selectedSong?.let { selectedSong ->
    if (showNotationImageExport) {
      NotationImageExportDialog(
        title = selectedSong.title,
        uiState = uiState,
        exportService = notationImageExportService,
        onDismiss = { showNotationImageExport = false },
      )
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
