package com.shaku.hero.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.AlertDialog
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.notation.NotationSettings

@Composable
fun HeroSettingsPopup(
  uiState: HeroSettingsUiState,
  showNotationSelector: Boolean,
  onLengthChanged: (ShakuhachiLength) -> Unit,
  onBpmChanged: (Int) -> Unit,
  onNotationChanged: (NotationSettings?) -> Unit,
  onUseCustomRange: (Boolean) -> Unit = {},
  showTimeSignatureMarker: Boolean = true,
) {
  var showSettings by remember { mutableStateOf(false) }

  IconButton(onClick = { showSettings = true }) {
    Icon(Icons.Filled.Settings, contentDescription = "Playback settings")
  }

  if (showSettings) {
    AlertDialog(
      onDismissRequest = { showSettings = false },
      title = { Text("Playback settings", style = MaterialTheme.typography.h6) },
      text = {
        HeroSettingsSection(
          uiState = uiState,
          showNotationSelector = showNotationSelector,
          isCompact = false,
          onLengthChanged = onLengthChanged,
          onBpmChanged = onBpmChanged,
          onNotationChanged = onNotationChanged,
          onUseCustomRange = onUseCustomRange,
          showTimeSignatureMarker = showTimeSignatureMarker,
        )
      },
      confirmButton = {
        TextButton(onClick = { showSettings = false }) { Text("Done") }
      },
      modifier = Modifier.fillMaxWidth(),
    )
  }
}
