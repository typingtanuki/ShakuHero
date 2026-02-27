package com.shaku.hero.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.MaterialTheme
import androidx.compose.material.darkColors
import androidx.compose.material.lightColors
import androidx.compose.runtime.Composable

private val DarkColorPalette =
    darkColors(
        primary = BambooPrimary,
        primaryVariant = BambooPrimaryVariant,
        secondary = BambooSecondary,
        background = DarkBackground,
        surface = DarkSurface,
        onPrimary = DarkOnPrimary,
        onSecondary = DarkOnSecondary,
        onBackground = DarkOnBackground,
        onSurface = DarkOnSurface,
    )

private val LightColorPalette =
    lightColors(
        primary = BambooPrimary,
        primaryVariant = BambooPrimaryVariant,
        secondary = BambooSecondary,
        background = LightBackground,
        surface = LightSurface,
        onPrimary = LightOnPrimary,
        onSecondary = LightOnSecondary,
        onBackground = LightOnBackground,
        onSurface = LightOnSurface,
    )

@Composable
fun ShakuHeroTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors =
        if (darkTheme) {
            DarkColorPalette
        } else {
            LightColorPalette
        }

    MaterialTheme(
        colors = colors,
        typography = Typography,
        shapes = Shapes,
        content = content,
    )
}
