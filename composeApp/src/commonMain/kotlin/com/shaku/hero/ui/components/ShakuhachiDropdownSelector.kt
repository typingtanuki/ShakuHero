package com.shaku.hero.ui.components

import androidx.compose.runtime.Composable
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.notation.RegisterGlyphSet
import com.shaku.hero.data.notation.ShakuhachiRegisterNotationConverter

/**
 * Reusable dropdown selector component for Shakuhachi length and register selections.
 * This is now a wrapper around the generic [HeroDropdown].
 */
@Composable
fun shakuhachiDropdownSelector(
  selectedLength: ShakuhachiLength,
  onLengthChanged: (ShakuhachiLength) -> Unit,
  selectedRegister: ShakuhachiRegister? = null,
  onRegisterChanged: ((ShakuhachiRegister) -> Unit)? = null,
  showRegister: Boolean = false,
) {
  HeroDropdown(
    label = "Length",
    options = ShakuhachiPitchDatabase.getAllLengths(),
    selected = selectedLength,
    onSelected = onLengthChanged,
    optionToText = { "${it.value} shaku" },
  )

  if (showRegister && selectedRegister != null && onRegisterChanged != null) {
    HeroDropdown(
      label = "Register",
      options = ShakuhachiPitchDatabase.getAllRegisters(),
      selected = selectedRegister,
      onSelected = onRegisterChanged,
      optionToText = { ShakuhachiRegisterNotationConverter.getLabel(it, RegisterGlyphSet.ROMAJI) },
    )
  }
}
