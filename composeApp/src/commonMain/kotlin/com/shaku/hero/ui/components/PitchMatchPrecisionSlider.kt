package com.shaku.hero.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Slider
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun PitchMatchPrecisionSlider(
  value: Float,
  onValueChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier) {
    Text(
      text = "Pitch Match Precision: ${(value * 100).toInt()}%",
      style = MaterialTheme.typography.subtitle2,
    )
    Text(
      text = "Higher values require a closer pitch match",
      style = MaterialTheme.typography.caption,
      color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f),
    )
    Slider(
      value = value,
      onValueChange = onValueChange,
      valueRange = 0f..1f,
      steps = 19,
      modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )
  }
}
