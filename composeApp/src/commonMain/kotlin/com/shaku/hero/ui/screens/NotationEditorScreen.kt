package com.shaku.hero.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Button
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shaku.hero.ui.components.NotationTextError
import com.shaku.hero.ui.components.NotationTextInput
import com.shaku.hero.ui.components.PageHeader
import com.shaku.hero.ui.components.SongNotationPreview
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

    NotationTextInput(
      value = notationText,
      onValueChange = onNotationTextChanged,
      errorMessage = errorMessage,
      label = "Song notation",
      placeholder = "Enter notation, for example: 乙ロメツメ",
      modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp, vertical = 8.dp),
    )
    NotationTextError(
      errorMessage = errorMessage,
      modifier = Modifier.padding(horizontal = 16.dp),
    )

    SongNotationPreview(
      uiState = uiState,
      modifier = Modifier.weight(2f).fillMaxWidth().padding(top = 8.dp),
    )
  }
}
