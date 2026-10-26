package com.shaku.hero.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.shaku.hero.ui.screens.ChallengeScreen
import com.shaku.hero.ui.screens.HeroScreen
import com.shaku.hero.ui.screens.PracticeHistoryScreen
import com.shaku.hero.ui.screens.SettingsScreen
import com.shaku.hero.ui.screens.mainMenuScreen
import com.shaku.hero.ui.screens.tunerScreen

/**
 * Navigation routes
 */
enum class AppRoute {
  MAIN_MENU,
  TUNER,
  HERO,
  CHALLENGE,
  SETTINGS,
  PRACTICE_HISTORY,
}

/**
 * Main navigation component
 */
@Composable
fun commonNavigation() {
  // Use rememberSaveable to preserve state across configuration changes
  var currentRoute by rememberSaveable { mutableStateOf(AppRoute.MAIN_MENU) }

  Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
    when (currentRoute) {
      AppRoute.MAIN_MENU ->
        mainMenuScreen(
          onNavigateToTuner = { currentRoute = AppRoute.TUNER },
          onNavigateToHero = { currentRoute = AppRoute.HERO },
          onNavigateToChallenge = { currentRoute = AppRoute.CHALLENGE },
          // onNavigateToTranscription removed - transcription now integrated into import
          onNavigateToSettings = { currentRoute = AppRoute.SETTINGS },
          onNavigateToPracticeHistory = { currentRoute = AppRoute.PRACTICE_HISTORY },
        )

      AppRoute.TUNER ->
        tunerScreen(
          onBack = {
            currentRoute = AppRoute.MAIN_MENU
          },
        )

      AppRoute.HERO ->
        HeroScreen(
          onBack = {
            currentRoute = AppRoute.MAIN_MENU
          },
        )

      AppRoute.CHALLENGE ->
        ChallengeScreen(
          onBack = {
            currentRoute = AppRoute.MAIN_MENU
          },
        )

      AppRoute.SETTINGS ->
        SettingsScreen(
          onBack = {
            currentRoute = AppRoute.MAIN_MENU
          },
        )

      AppRoute.PRACTICE_HISTORY ->
        PracticeHistoryScreen(onBack = { currentRoute = AppRoute.MAIN_MENU })
    }
  }
}
