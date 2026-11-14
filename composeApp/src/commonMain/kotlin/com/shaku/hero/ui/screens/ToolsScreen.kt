package com.shaku.hero.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Button
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun ToolsScreen(
  onBack: () -> Unit,
  onOpenTuner: () -> Unit,
  onOpenAnnotation: () -> Unit,
  onOpenImport: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxSize().padding(24.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Button(onClick = onBack) { Text("Back") }
      Text("Tools", style = MaterialTheme.typography.h5)
    }
    Button(onClick = onOpenTuner, modifier = Modifier.fillMaxWidth()) { Text("Tuner") }
    Button(onClick = onOpenAnnotation, modifier = Modifier.fillMaxWidth()) { Text("Annotation") }
    Text("Import", style = MaterialTheme.typography.h6)
    Button(onClick = onOpenImport, modifier = Modifier.fillMaxWidth()) { Text("Import song") }
  }
}
