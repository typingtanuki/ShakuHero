package com.shaku.hero.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Button
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shaku.hero.ui.components.PageHeader
import com.shaku.hero.ui.components.SongNotationDisplay
import com.shaku.hero.ui.components.SongPlaybackUiState

@Composable
fun NotationEditorScreen(
  uiState: SongPlaybackUiState,
  notationText: String,
  errorMessage: String?,
  reviewNoteNumbers: List<Int>,
  transcriptionLengthWarning: String?,
  onNotationTextChanged: (String) -> Unit,
  onBack: () -> Unit,
  onUseNotation: () -> Unit,
) {
  Column(modifier = Modifier.fillMaxSize()) {
    PageHeader(
      title = "Review notation",
      onBack = onBack,
      backDescription = "Back to song selection",
      actions = {
        Button(onClick = onUseNotation, enabled = uiState.songNotes.isNotEmpty() && errorMessage == null) {
          Text("Use notation")
        }
      },
    )
    if (transcriptionLengthWarning != null) {
      Text(
        transcriptionLengthWarning,
        color = MaterialTheme.colors.error,
        style = MaterialTheme.typography.caption,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      )
    }

    if (reviewNoteNumbers.isNotEmpty()) {
      Text(
        "Imported audio had low-confidence pitch events at original notes ${reviewNoteNumbers.joinToString(", ")}.",
        color = MaterialTheme.colors.error,
        style = MaterialTheme.typography.caption,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      )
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
