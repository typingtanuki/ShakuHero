package com.shaku.hero.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun NotationTextInput(
  value: String,
  onValueChange: (String) -> Unit,
  errorMessage: String?,
  label: String,
  placeholder: String,
  modifier: Modifier = Modifier,
) {
  OutlinedTextField(
    value = value,
    onValueChange = onValueChange,
    modifier = modifier.fillMaxWidth(),
    label = { Text(label) },
    placeholder = { Text(placeholder) },
    isError = errorMessage != null,
  )
}

@Composable
fun NotationTextError(
  errorMessage: String?,
  modifier: Modifier = Modifier,
) {
  errorMessage?.let { message ->
    Text(
      message,
      color = MaterialTheme.colors.error,
      style = MaterialTheme.typography.caption,
      modifier = modifier.fillMaxWidth(),
    )
  }
}

@Composable
fun SongNotationPreview(
  uiState: SongPlaybackUiState,
  modifier: Modifier = Modifier,
) {
  SongNotationDisplay(uiState = uiState, modifier = modifier)
}
