package com.shaku.hero.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.ui.components.PageHeader
import com.shaku.hero.ui.components.songImportSection
import com.shaku.hero.viewmodel.HeroViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun ImportScreen(
  onBack: () -> Unit,
  onSongReady: (ShakuhachiSong) -> Unit,
  onReviewTranscription: (String?) -> Unit,
  viewModel: HeroViewModel = koinViewModel<HeroViewModel>(),
) {
  val uiState by viewModel.uiState.collectAsState()
  var prepared by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) {
    when {
      uiState.showAnnotationWorkspace -> viewModel.closeAnnotationWorkspace()
      uiState.showNotationEditor -> viewModel.closeNotationEditor()
      uiState.showSongPlayback -> viewModel.backToSelection()
    }
    prepared = true
  }
  LaunchedEffect(
    prepared,
    uiState.showAnnotationWorkspace,
    uiState.annotationDraftId,
    uiState.showNotationEditor,
    uiState.showSongPlayback,
    uiState.selectedSong?.id,
  ) {
    if (!prepared) return@LaunchedEffect
    when {
      uiState.showAnnotationWorkspace -> uiState.annotationDraftId?.let(onReviewTranscription)
      uiState.showNotationEditor -> onReviewTranscription(null)
      uiState.showSongPlayback -> uiState.selectedSong?.let(onSongReady)
    }
  }
  DisposableEffect(viewModel) {
    onDispose {
      viewModel.cancelFileImport()
      viewModel.stopMidiPreview()
    }
  }

  Column(
    modifier = Modifier.fillMaxSize().padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    PageHeader(title = "Import", onBack = onBack, backDescription = "Back to Tools")

    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      songImportSection(
        uiState = uiState,
        previewState =
          uiState.copy(
            songNotes = uiState.notationPreviewNotes,
            selectedSong = uiState.selectedSong?.copy(notes = uiState.notationPreviewNotes, kinkoScoreTiming = null),
            currentNoteIndex = 0,
            playbackNoteIndex = 0,
            totalNotes = uiState.notationPreviewNotes.size,
          ),
        previewError = uiState.notationEditorError,
        errorTitle = uiState.errorTitle,
        errorMessage = uiState.errorMessage,
        onSongSelected = viewModel::selectSong,
        onPreviewMidiTrack = viewModel::previewImportedMidiTrack,
        onSongStringInputChanged = viewModel::setSongStringInput,
        onImportSongString = viewModel::importSongString,
        onImportFile = viewModel::importFile,
        onLengthChanged = viewModel::setLength,
        onLengthModeChanged = viewModel::setLengthSelectionMode,
        onMidiNoteSimplificationModeChanged = viewModel::setMidiNoteSimplificationMode,
        onMidiPitchFitModeChanged = viewModel::setMidiPitchFitMode,
        onUseCustomRange = viewModel::useCustomRange,
        onClearError = viewModel::clearError,
      )
    }
  }
}
