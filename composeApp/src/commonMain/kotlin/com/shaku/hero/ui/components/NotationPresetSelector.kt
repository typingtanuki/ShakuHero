package com.shaku.hero.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.shaku.hero.data.notation.NotationPreset
import com.shaku.hero.data.notation.NotationSettings

object NotationPresetCatalog {
  val builtInPresets =
    listOf(
      NotationPreset.Kinko,
      NotationPreset.Ksk,
      NotationPreset.Chikuho,
      NotationPreset.Tozan,
      NotationPreset.Myoan,
      NotationPreset.MyoanNumbers,
      NotationPreset.Western,
    )

  fun matchingBuiltIn(settings: NotationSettings): NotationPreset? = builtInPresets.find { it.isSame(settings) }

  fun label(preset: NotationPreset?): String =
    when (preset) {
      NotationPreset.Kinko -> "Kinko"
      NotationPreset.Ksk -> "KSK"
      NotationPreset.Chikuho -> "Chikuho"
      NotationPreset.Tozan -> "Tozan"
      NotationPreset.Myoan -> "Myōan"
      NotationPreset.MyoanNumbers -> "Myōan numbers"
      NotationPreset.Western -> "Western"
      NotationPreset.Dynamic -> "Dynamic"
      is NotationPreset.Custom, null -> "Custom"
    }
}

@Composable
fun NotationPresetSelector(
  options: List<NotationPreset?>,
  selectedPreset: NotationPreset?,
  onPresetSelected: (NotationPreset?) -> Unit,
  modifier: Modifier = Modifier,
  label: String = "Notation",
) {
  HeroDropdown(
    label = label,
    options = options,
    selected = selectedPreset,
    onSelected = onPresetSelected,
    modifier = modifier,
    optionToText = NotationPresetCatalog::label,
  )
}
