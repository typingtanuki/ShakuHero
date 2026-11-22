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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shaku.hero.ui.components.ActionCardButton
import com.shaku.hero.ui.components.PageHeader

@Composable
fun ToolsScreen(
  onBack: () -> Unit,
  onOpenTuner: () -> Unit,
  onOpenAnnotation: () -> Unit,
  onOpenImport: () -> Unit,
  onOpenReviewTrial: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxSize().padding(24.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    PageHeader(title = "Tools", onBack = onBack, backDescription = "Back to main menu")
    Column(
      modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      ActionCardButton(
        title = "Tuner",
        icon = Icons.Default.Tune,
        onClick = onOpenTuner,
        backgroundColor = MaterialTheme.colors.secondary,
        contentColor = MaterialTheme.colors.onSecondary,
        modifier = Modifier.fillMaxWidth(),
      )
      ActionCardButton(
        title = "Annotation",
        icon = Icons.Default.Edit,
        onClick = onOpenAnnotation,
        backgroundColor = MaterialTheme.colors.primary,
        contentColor = MaterialTheme.colors.onPrimary,
        modifier = Modifier.fillMaxWidth(),
      )
      ActionCardButton(
        title = "Review trial (temporary)",
        icon = Icons.Default.Edit,
        onClick = onOpenReviewTrial,
        backgroundColor = MaterialTheme.colors.surface,
        contentColor = MaterialTheme.colors.onSurface,
        modifier = Modifier.fillMaxWidth(),
      )
      Text("Import", style = MaterialTheme.typography.h6)
      ActionCardButton(
        title = "Import song",
        icon = Icons.Default.LibraryMusic,
        onClick = onOpenImport,
        backgroundColor = MaterialTheme.colors.surface,
        contentColor = MaterialTheme.colors.onSurface,
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}
