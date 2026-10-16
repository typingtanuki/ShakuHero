package com.shaku.hero.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import com.shaku.hero.data.notation.NotationFont
import com.shaku.hero.data.notation.NotationSettings
import com.shaku.hero.data.notation.ShakuhachiNotation

@Composable
internal fun NotationScale(
  settings: NotationSettings,
  content: @Composable () -> Unit,
) {
  val density = LocalDensity.current
  val scale = ShakuhachiNotation(settings).notationFontScale()
  CompositionLocalProvider(
    LocalDensity provides Density(density.density * scale, density.fontScale * scale),
    content = content,
  )
}

internal fun NotationSettings.fontFamily(): FontFamily =
  when (notationFont) {
    NotationFont.READABLE -> FontFamily.Default
    NotationFont.CLASSICAL -> FontFamily.Cursive
  }

internal fun ShakuhachiNotation.fontFamily(): FontFamily =
  when (notationFont()) {
    NotationFont.READABLE -> FontFamily.Default
    NotationFont.CLASSICAL -> FontFamily.Cursive
  }
