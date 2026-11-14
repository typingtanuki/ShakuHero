package com.shaku.hero.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Button
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shaku.hero.ui.components.HoverTooltip
import com.shaku.hero.ui.components.SongNotationDisplay
import com.shaku.hero.ui.components.SongPlaybackUiState

@Composable
fun NotationEditorScreen(
  uiState: SongPlaybackUiState,
  notationText: String,
  errorMessage: String?,
  onNotationTextChanged: (String) -> Unit,
  onBack: () -> Unit,
  onUseNotation: () -> Unit,
) {
  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      HoverTooltip("Back to song selection") {
        IconButton(onClick = onBack) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to song selection")
        }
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
