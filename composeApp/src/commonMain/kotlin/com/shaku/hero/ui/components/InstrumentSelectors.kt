package com.shaku.hero.ui.components

import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.shaku.hero.data.ShakuhachiLength

@Composable
fun ShakuhachiLengthSelector(
  selectedLength: ShakuhachiLength,
  onLengthSelected: (ShakuhachiLength) -> Unit,
  modifier: Modifier = Modifier,
  label: String = "Length",
) {
  HeroDropdown(
    label = label,
    options = ShakuhachiLength.allLengths,
    selected = selectedLength,
    onSelected = onLengthSelected,
    modifier = modifier,
    optionToText = { "${it.value} shaku" },
  )
}

@Composable
fun CustomPitchRangeToggle(
  isAvailable: Boolean,
  isEnabled: Boolean,
  onEnabledChange: (Boolean) -> Unit,
) {
  if (isAvailable) {
    TextButton(onClick = { onEnabledChange(!isEnabled) }) {
      Text(if (isEnabled) "Using custom tuning range" else "Use custom tuning range")
    }
  }
}
