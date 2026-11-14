package com.shaku.hero.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Button
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shaku.hero.ui.PlayMode

@Composable
fun PlayModeSelectionScreen(
  onBack: () -> Unit,
  onSelectMode: (PlayMode) -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxSize().padding(24.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Button(onClick = onBack) { Text("Back") }
      Text("Choose a mode", style = MaterialTheme.typography.h5)
    }
    Column(
      modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      PlayMode.entries.forEach { mode ->
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Button(onClick = { onSelectMode(mode) }, modifier = Modifier.fillMaxWidth()) {
            Text(mode.title)
          }
          Text(mode.description, style = MaterialTheme.typography.caption)
        }
      }
    }
  }
}
