package com.shaku.hero.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import com.shaku.hero.data.notation.NotationFont
import com.shaku.hero.data.notation.NotationSettings
import com.shaku.hero.data.notation.ShakuhachiNotation
import org.jetbrains.compose.resources.Font
import shaku_hero.composeapp.generated.resources.Res
import shaku_hero.composeapp.generated.resources.nagayama_kai08

internal val LocalNotationFontFamily = compositionLocalOf<FontFamily> { FontFamily.Default }

@Composable
internal fun NotationScale(
  settings: NotationSettings,
  content: @Composable () -> Unit,
) {
  val density = LocalDensity.current
  val scale = ShakuhachiNotation(settings).notationFontScale()
  val handwrittenFont =
    if (settings.notationFont == NotationFont.CLASSICAL) Font(Res.font.nagayama_kai08) else null
  val fontFamily =
    remember(settings.notationFont, handwrittenFont) {
      handwrittenFont?.let { FontFamily(it) } ?: FontFamily.Default
    }
  CompositionLocalProvider(
    LocalDensity provides Density(density.density * scale, density.fontScale * scale),
    LocalNotationFontFamily provides fontFamily,
    content = content,
  )
}
