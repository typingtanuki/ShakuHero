package com.shaku.hero.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.AlertDialog
import androidx.compose.material.Button
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Mic
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.ui.components.HeroDropdown
import com.shaku.hero.ui.components.SongPlaybackSection
import com.shaku.hero.ui.toClipEntry
import com.shaku.hero.viewmodel.FluteTranscriptionViewModel
import io.github.vinceglb.filekit.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.core.PickerType
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun FluteTranscriptionScreen(
  onBack: () -> Unit,
  viewModel: FluteTranscriptionViewModel = koinViewModel<FluteTranscriptionViewModel>(),
) {
  val uiState by viewModel.uiState.collectAsState()
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()

  val launcher =
    rememberFilePickerLauncher(
      type = PickerType.File(extensions = listOf("wav", "wave", "mp3")),
      onResult = { file ->
        file?.path?.let { viewModel.importAudioFile(it) }
      },
    )

  Column(
    modifier = Modifier.fillMaxSize(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.fillMaxWidth().padding(8.dp),
    ) {
      IconButton(onClick = onBack) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Main Menu")
      }
      Spacer(modifier = Modifier.width(8.dp))
      Icon(Icons.Default.Mic, contentDescription = null)
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        "Flute Transcription",
        style = MaterialTheme.typography.h5.copy(fontWeight = FontWeight.Bold),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      HeroDropdown(
        label = "Length",
        options = ShakuhachiPitchDatabase.getAllLengths(),
        selected = uiState.selectedLength,
        onSelected = { viewModel.setLength(it) },
        optionToText = { "${it.value} shaku" },
        modifier = Modifier.weight(1f),
      )

      HeroDropdown(
        label = "BPM",
        options = listOf(40, 50, 60, 72, 80, 90, 100, 120),
        selected = uiState.bpm,
        onSelected = { viewModel.setBpm(it) },
        optionToText = { "$it BPM" },
        modifier = Modifier.weight(1f),
      )
    }

    Spacer(modifier = Modifier.height(8.dp))

    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Button(
        onClick = { launcher.launch() },
        modifier = Modifier.height(44.dp),
      ) {
        Text("Import Audio Recording")
      }
      Spacer(modifier = Modifier.width(12.dp))
      Text(
        uiState.selectedFileName ?: "No file selected",
        style = MaterialTheme.typography.body2,
        color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f),
        maxLines = 1,
      )
    }

    Spacer(modifier = Modifier.height(8.dp))

    if (uiState.isProcessing) {
      LinearProgressIndicator(
        progress = uiState.processingProgress,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
      )
      Spacer(modifier = Modifier.height(4.dp))
    }

    Text(
      uiState.statusMessage,
      style = MaterialTheme.typography.caption,
      modifier = Modifier.padding(horizontal = 12.dp),
      color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f),
    )

    Spacer(modifier = Modifier.height(8.dp))

    if (uiState.selectedSong != null) {
      SongPlaybackSection(
        uiState = uiState,
        onBackToSelection = onBack,
        onPlayPause = {
          if (uiState.isPlaying) {
            viewModel.pausePlaying()
          } else {
            viewModel.playSongByMachine()
          }
        },
        onStop = { viewModel.stopPlaying() },
        onToggleMicrophone = {},
        onNoteClick = { viewModel.onNoteClicked(it) },
        onCopySong = {
          val songString = viewModel.getSongNotationString()
          scope.launch {
            clipboard.setClipEntry(songString.toClipEntry())
          }
        },
      )
    }
  }

  if (uiState.errorTitle != null && uiState.errorMessage != null) {
    AlertDialog(
      onDismissRequest = { viewModel.clearError() },
      title = { Text(uiState.errorTitle!!) },
      text = { Text(uiState.errorMessage!!) },
      confirmButton = {
        TextButton(onClick = { viewModel.clearError() }) {
          Text("OK")
        }
      },
    )
  }
}
