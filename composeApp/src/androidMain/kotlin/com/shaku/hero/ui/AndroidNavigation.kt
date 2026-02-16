package com.shaku.hero.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.ui.screens.HeroScreen
import com.shaku.hero.ui.screens.MainMenuScreen
import com.shaku.hero.ui.screens.TunerScreen

/**
 * Android-specific navigation component that handles the system back button
 */
@Composable
fun AndroidNavigation(audioCapture: AudioCapture) {
    // Use rememberSaveable to preserve state across configuration changes
    var currentRoute by rememberSaveable { mutableStateOf(AppRoute.MAIN_MENU) }

    // Handle Android back button press - only when not on main menu
    if (currentRoute != AppRoute.MAIN_MENU) {
        BackHandler(onBack = { currentRoute = AppRoute.MAIN_MENU })
    }

    when (currentRoute) {
        AppRoute.MAIN_MENU ->
            MainMenuScreen(
                onNavigateToTuner = { currentRoute = AppRoute.TUNER },
                onNavigateToHero = { currentRoute = AppRoute.HERO },
            )

        AppRoute.TUNER ->
            TunerScreen(
                onBack = {
                    currentRoute = AppRoute.MAIN_MENU
                },
                audioCapture,
            )

        AppRoute.HERO ->
            HeroScreen(
                onBack = {
                    currentRoute = AppRoute.MAIN_MENU
                },
                audioCapture,
            )
    }
}
