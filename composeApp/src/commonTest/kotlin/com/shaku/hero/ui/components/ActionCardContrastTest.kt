package com.shaku.hero.ui.components

import androidx.compose.ui.graphics.Color
import com.shaku.hero.ui.theme.BambooPrimary
import com.shaku.hero.ui.theme.BambooSecondary
import com.shaku.hero.ui.theme.DarkOnPrimary
import com.shaku.hero.ui.theme.DarkOnSecondary
import com.shaku.hero.ui.theme.LightOnPrimary
import com.shaku.hero.ui.theme.LightOnSecondary
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertTrue

class ActionCardContrastTest {
  @Test
  fun actionCardColorsMeetNormalTextContrastInBothThemes() {
    assertContrastAtLeastAa("light primary", BambooPrimary, LightOnPrimary)
    assertContrastAtLeastAa("light secondary", BambooSecondary, LightOnSecondary)
    assertContrastAtLeastAa("dark primary", BambooPrimary, DarkOnPrimary)
    assertContrastAtLeastAa("dark secondary", BambooSecondary, DarkOnSecondary)
  }

  private fun assertContrastAtLeastAa(
    name: String,
    background: Color,
    foreground: Color,
  ) {
    val backgroundLuminance = relativeLuminance(background)
    val foregroundLuminance = relativeLuminance(foreground)
    val lighter = maxOf(backgroundLuminance, foregroundLuminance)
    val darker = minOf(backgroundLuminance, foregroundLuminance)
    val contrastRatio = (lighter + 0.05) / (darker + 0.05)

    assertTrue(contrastRatio >= 4.5, "$name card text contrast was $contrastRatio:1")
  }

  private fun relativeLuminance(color: Color): Double {
    val red = linearize(color.red.toDouble())
    val green = linearize(color.green.toDouble())
    val blue = linearize(color.blue.toDouble())
    return 0.2126 * red + 0.7152 * green + 0.0722 * blue
  }

  private fun linearize(component: Double): Double =
    if (component <= 0.04045) {
      component / 12.92
    } else {
      ((component + 0.055) / 1.055).pow(2.4)
    }
}
