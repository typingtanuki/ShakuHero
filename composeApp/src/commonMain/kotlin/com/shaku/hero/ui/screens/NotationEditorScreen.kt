package com.shaku.hero.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.Button
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shaku.hero.data.PrintedScoreDraft
import com.shaku.hero.ui.components.SongNotationDisplay
import com.shaku.hero.ui.components.SongPlaybackUiState
import io.github.vinceglb.filekit.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.core.PickerType

@Composable
fun NotationEditorScreen(
  uiState: SongPlaybackUiState,
  notationText: String,
  errorMessage: String?,
  onNotationTextChanged: (String) -> Unit,
  onBack: () -> Unit,
  onUseNotation: () -> Unit,
  onAlignAudio: (String, String) -> Unit,
  onScoreAudioMatchChanged: (Int, Int?) -> Unit,
) {
  val audioLauncher =
    rememberFilePickerLauncher(
      type = PickerType.File(extensions = listOf("wav", "mp3")),
      onResult = { file -> file?.path?.let { path -> onAlignAudio(path, file.name) } },
    )
  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(onClick = onBack) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to song selection")
      }
      Text(
        "Review notation",
        modifier = Modifier.weight(1f),
        style = MaterialTheme.typography.h6.copy(fontWeight = FontWeight.Bold),
      )
      Button(onClick = onUseNotation, enabled = uiState.songNotes.isNotEmpty() && errorMessage == null) {
        Text("Use notation")
      }
    }

    uiState.scoreReviewDraft?.let { draft ->
      Text(
        "Initial OCR confidence by candidate event",
        style = MaterialTheme.typography.caption,
        modifier = Modifier.padding(horizontal = 12.dp),
      )
      LazyRow(modifier = Modifier.fillMaxWidth()) {
        itemsIndexed(draft.candidates) { index, candidate ->
          Text(
            "${index + 1}: ${(candidate.confidence * 100).toInt()}%",
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            color =
              if (candidate.confidence < PrintedScoreDraft.REVIEW_CONFIDENCE_THRESHOLD) {
                MaterialTheme.colors.error
              } else {
                MaterialTheme.colors.onSurface
              },
          )
        }
      }
      if (draft.unrecognizedText.isNotEmpty()) {
        Text(
          "Unrecognized text: ${draft.unrecognizedText.joinToString()}",
          color = MaterialTheme.colors.error,
          style = MaterialTheme.typography.caption,
          modifier = Modifier.padding(horizontal = 12.dp),
        )
      }
      if (uiState.selectedSong?.sourceScoreImageRef != null) {
        Text(
          "The original score image is retained locally with this song.",
          style = MaterialTheme.typography.caption,
          modifier = Modifier.padding(horizontal = 12.dp),
        )
      }
      Text(
        "Align a WAV or MP3 recording to these notes. Matches are pitch-based estimates; review them before applying audio durations.",
        style = MaterialTheme.typography.caption,
        modifier = Modifier.padding(horizontal = 12.dp),
      )
      TextButton(onClick = { audioLauncher.launch() }, enabled = !uiState.isAligningAudio) {
        Text(if (uiState.isAligningAudio) "Aligning recording…" else "Align recording")
      }
      if (draft.audioAlignment.isNotEmpty()) {
        LazyColumn(modifier = Modifier.fillMaxWidth().height(132.dp)) {
          items(draft.audioAlignment, key = { event -> event.scoreIndex }) { event ->
            var expanded by remember(event.scoreIndex) { mutableStateOf(false) }
            val scoreNote = uiState.songNotes.getOrNull(event.scoreIndex)
            val audioNote = event.audioIndex?.let { index -> draft.audioNotes.getOrNull(index) }
            val confidenceLabel = if (event.manuallyCorrected) "manual" else "${(event.confidence * 100).toInt()}%"
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                "Score ${event.scoreIndex + 1}: ${scoreNote?.note ?: "?"} ${scoreNote?.register ?: ""}",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.caption,
              )
              Text(
                audioNote?.let { note ->
                  "Audio ${event.audioIndex + 1}: ${note.note} ${note.register}, ${note.measuredDurationMs ?: 0} ms ($confidenceLabel)"
                } ?: "No audio match",
                style = MaterialTheme.typography.caption,
              )
              TextButton(onClick = { expanded = true }) { Text("Correct") }
              DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(
                  onClick = {
                    onScoreAudioMatchChanged(event.scoreIndex, null)
                    expanded = false
                  },
                ) {
                  Text("No match")
                }
                draft.audioNotes.forEachIndexed { audioIndex, note ->
                  DropdownMenuItem(
                    onClick = {
                      onScoreAudioMatchChanged(event.scoreIndex, audioIndex)
                      expanded = false
                    },
                  ) {
                    Text("Audio ${audioIndex + 1}: ${note.note} ${note.register}")
                  }
                }
              }
            }
          }
        }
      }
    }

    OutlinedTextField(
      value = notationText,
      onValueChange = onNotationTextChanged,
      modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp, vertical = 8.dp),
      label = { Text("Song notation") },
      placeholder = { Text("Enter notation, for example: 乙ロメツメ") },
      isError = errorMessage != null,
    )
    if (errorMessage != null) {
      Text(
        errorMessage,
        color = MaterialTheme.colors.error,
        style = MaterialTheme.typography.caption,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      )
    }

    Box(modifier = Modifier.weight(2f).fillMaxWidth().padding(top = 8.dp)) {
      SongNotationDisplay(uiState = uiState, onNoteClick = {})
    }
  }
}
