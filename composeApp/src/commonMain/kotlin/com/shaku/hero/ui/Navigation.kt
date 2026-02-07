package com.shaku.hero.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.shaku.hero.ui.screens.HeroScreen
import com.shaku.hero.ui.screens.MainMenuScreen
import com.shaku.hero.ui.screens.TunerScreen
import com.shaku.hero.audio.AudioCapture

/**
 * Navigation routes
 */
enum class AppRoute {
    MAIN_MENU,
    TUNER,
    HERO
}

/**
 * Main navigation component
 */
@Composable
fun MainNavigation(audioCapture: AudioCapture) {
    var currentRoute by remember { mutableStateOf(AppRoute.MAIN_MENU) }

    when (currentRoute) {
        AppRoute.MAIN_MENU -> MainMenuScreen(
            onNavigateToTuner = { currentRoute = AppRoute.TUNER },
            onNavigateToHero = { currentRoute = AppRoute.HERO }
        )

        AppRoute.TUNER -> TunerScreen(
            onBack = { currentRoute = AppRoute.MAIN_MENU; },
            audioCapture
        )

        AppRoute.HERO -> HeroScreen(
            onBack = { currentRoute = AppRoute.MAIN_MENU; },
            audioCapture
        )
    }
}
