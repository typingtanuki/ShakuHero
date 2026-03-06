package com.shaku.hero.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.ui.screens.heroScreen
import com.shaku.hero.ui.screens.mainMenuScreen
import com.shaku.hero.ui.screens.tunerScreen

/**
 * Navigation routes
 */
enum class AppRoute {
    MAIN_MENU,
    TUNER,
    HERO,
}

/**
 * Main navigation component
 */
@Composable
fun mainNavigation(audioCapture: AudioCapture) {
    // Use rememberSaveable to preserve state across configuration changes
    var currentRoute by rememberSaveable { mutableStateOf(AppRoute.MAIN_MENU) }

    when (currentRoute) {
        AppRoute.MAIN_MENU ->
            mainMenuScreen(
                onNavigateToTuner = { currentRoute = AppRoute.TUNER },
                onNavigateToHero = { currentRoute = AppRoute.HERO },
            )

        AppRoute.TUNER ->
            tunerScreen(
                onBack = {
                    currentRoute = AppRoute.MAIN_MENU
                },
                audioCapture,
            )

        AppRoute.HERO ->
            heroScreen(
                onBack = {
                    currentRoute = AppRoute.MAIN_MENU
                },
                audioCapture,
            )
    }
}
