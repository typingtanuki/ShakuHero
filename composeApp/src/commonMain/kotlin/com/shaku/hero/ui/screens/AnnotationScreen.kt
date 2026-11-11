package com.shaku.hero.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Button
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shaku.hero.ui.components.HeroDropdown
import com.shaku.hero.viewmodel.AnnotationViewModel
import com.shaku.hero.viewmodel.AudioAnnotationAction
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun AnnotationScreen(
  onBack: () -> Unit,
  viewModel: AnnotationViewModel = koinViewModel(),
) {
  val state by viewModel.uiState.collectAsState()
  DisposableEffect(viewModel) {
    onDispose { viewModel.stopPlayback() }
  }
  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Button(onClick = onBack) { Text("Back") }
    Text("Audio annotation", style = MaterialTheme.typography.h5)
    Text(
      "Choose a GOT recording. The original audio plays at half speed. Mark each event while listening; " +
        "timings are printed to application logs relative to playback start.",
    )
    if (state.songs.isNotEmpty()) {
      HeroDropdown(
        label = "GOT recording",
        options = state.songs,
        selected = state.selectedSong ?: state.songs.first(),
        onSelected = viewModel::selectSong,
        optionToText = { song -> song.title },
      )
    } else {
      Text("No GOT recordings are available in this build.")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Button(
        onClick = viewModel::startPlayback,
        enabled = state.selectedSong != null && !state.isPlaying && !state.isPreparing,
      ) {
        Text("Play at 1/2 speed")
      }
      Button(
        onClick = viewModel::stopPlayback,
        enabled = state.isPlaying || state.isPreparing,
      ) {
        Text("Stop")
      }
    }
    Text(state.status)
    Text("Markers logged this session: ${state.annotationCount}")
    Text("Annotation markers", style = MaterialTheme.typography.h6)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      AnnotationButton("Start of note", state.isPlaying) { viewModel.record(AudioAnnotationAction.NOTE_START) }
      AnnotationButton("Between notes", state.isPlaying) { viewModel.record(AudioAnnotationAction.BETWEEN_NOTES) }
      AnnotationButton("End of note", state.isPlaying) { viewModel.record(AudioAnnotationAction.NOTE_END) }
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      AnnotationButton("Atari", state.isPlaying) { viewModel.record(AudioAnnotationAction.ATARI) }
      AnnotationButton("Vibrato", state.isPlaying) { viewModel.record(AudioAnnotationAction.VIBRATO) }
    }
    Spacer(Modifier.height(8.dp))
    Text("Atari marks a player articulation between notes. Tap Vibrato while the sustained note is being played.")
  }
}

@Composable
private fun RowScope.AnnotationButton(
  label: String,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  Button(onClick = onClick, enabled = enabled, modifier = Modifier.weight(1f)) {
    Text(label)
  }
}
