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

/**
 * A slider component for adjusting the volume threshold.
 *
 * @param value The current volume threshold value (0 to 100)
 * @param onValueChange Callback when the value changes
 * @param modifier Modifier for the component
 */
@Composable
fun VolumeThresholdSlider(
  value: Float,
  onValueChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier) {
    Text(
      text = "Volume Threshold: ${value.toInt()}",
      style = MaterialTheme.typography.subtitle2,
    )
    Text(
      text = "Adjust sensitivity for note detection (lower = more sensitive)",
      style = MaterialTheme.typography.caption,
      color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f),
    )
    Slider(
      value = value,
      onValueChange = onValueChange,
      valueRange = 0f..100f,
      steps = 99, // 100 steps between 0 and 100
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(top = 8.dp),
    )
    Text(
      text =
        "Current: " +
          when {
            value < 3f -> "Very Sensitive"
            value < 7f -> "Sensitive"
            value < 15f -> "Normal"
            else -> "Less Sensitive"
          },
      style = MaterialTheme.typography.caption,
      modifier = Modifier.padding(top = 4.dp),
    )
  }
}
