package com.shaku.hero.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.School
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shaku.hero.ui.PlayMode
import com.shaku.hero.ui.components.ActionCardButton
import com.shaku.hero.ui.components.PageHeader

@Composable
fun PlayModeSelectionScreen(
  onBack: () -> Unit,
  onSelectMode: (PlayMode) -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxSize().padding(24.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    PageHeader(title = "Choose a mode", onBack = onBack, backDescription = "Back to main menu")
    Column(
      modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      PlayMode.entries.forEach { mode ->
        val icon =
          when (mode) {
            PlayMode.LISTEN -> Icons.Default.Headphones
            PlayMode.TRAINING -> Icons.Default.PlayArrow
            PlayMode.PLAY_ALONG -> Icons.Default.MusicNote
            PlayMode.CHALLENGE -> Icons.Default.EmojiEvents
            PlayMode.LEARN -> Icons.Default.School
          }
        val backgroundColor =
          when (mode) {
            PlayMode.LISTEN, PlayMode.PLAY_ALONG -> MaterialTheme.colors.secondary
            PlayMode.TRAINING, PlayMode.CHALLENGE -> MaterialTheme.colors.primary
            PlayMode.LEARN -> MaterialTheme.colors.surface
          }
        val contentColor =
          when (mode) {
            PlayMode.LISTEN, PlayMode.PLAY_ALONG -> MaterialTheme.colors.onSecondary
            PlayMode.TRAINING, PlayMode.CHALLENGE -> MaterialTheme.colors.onPrimary
            PlayMode.LEARN -> MaterialTheme.colors.onSurface
          }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          ActionCardButton(
            title = mode.title,
            icon = icon,
            onClick = { onSelectMode(mode) },
            backgroundColor = backgroundColor,
            contentColor = contentColor,
            modifier = Modifier.fillMaxWidth(),
          )
          Text(mode.description, style = MaterialTheme.typography.caption)
        }
      }
    }
  }
}
