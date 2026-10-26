package com.shaku.hero.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.ui.screens.BeginnerCourseScreen
import com.shaku.hero.ui.screens.ChallengeScreen
import com.shaku.hero.ui.screens.HeroScreen
import com.shaku.hero.ui.screens.PracticeHistoryScreen
import com.shaku.hero.ui.screens.SettingsScreen
import com.shaku.hero.ui.screens.mainMenuScreen
import com.shaku.hero.ui.screens.tunerScreen

/**
 * Android-specific navigation component that handles the system back button
 */
@Composable
fun AndroidNavigation(onRequestMicrophonePermission: () -> Unit) {
  // Use rememberSaveable to preserve state across configuration changes
  var currentRoute by rememberSaveable { mutableStateOf(AppRoute.MAIN_MENU) }
  var initialSong by remember { mutableStateOf<ShakuhachiSong?>(null) }

  // Handle Android back button press - only when not on main menu
  if (currentRoute != AppRoute.MAIN_MENU) {
    BackHandler(
      onBack = {
        initialSong = null
        currentRoute = AppRoute.MAIN_MENU
      },
    )
  }

  when (currentRoute) {
    AppRoute.MAIN_MENU ->
      mainMenuScreen(
        onNavigateToTuner = { currentRoute = AppRoute.TUNER },
        onNavigateToHero = { currentRoute = AppRoute.HERO },
        onNavigateToChallenge = { currentRoute = AppRoute.CHALLENGE },
        onNavigateToSettings = { currentRoute = AppRoute.SETTINGS },
        onNavigateToPracticeHistory = { currentRoute = AppRoute.PRACTICE_HISTORY },
        onNavigateToBeginnerCourse = { currentRoute = AppRoute.BEGINNER_COURSE },
      )

    AppRoute.TUNER ->
      tunerScreen(
        onBack = {
          currentRoute = AppRoute.MAIN_MENU
        },
        onRequestMicrophonePermission = onRequestMicrophonePermission,
      )

    AppRoute.HERO ->
      HeroScreen(
        onBack = {
          initialSong = null
          currentRoute = AppRoute.MAIN_MENU
        },
        initialSong = initialSong,
        onRequestMicrophonePermission = onRequestMicrophonePermission,
      )

    AppRoute.CHALLENGE ->
      ChallengeScreen(
        onBack = {
          currentRoute = AppRoute.MAIN_MENU
        },
        onRequestMicrophonePermission = onRequestMicrophonePermission,
      )

    AppRoute.SETTINGS ->
      SettingsScreen(
        onBack = {
          currentRoute = AppRoute.MAIN_MENU
        },
      )

    AppRoute.PRACTICE_HISTORY ->
      PracticeHistoryScreen(onBack = { currentRoute = AppRoute.MAIN_MENU })

    AppRoute.BEGINNER_COURSE ->
      BeginnerCourseScreen(
        onBack = { currentRoute = AppRoute.MAIN_MENU },
        onPracticeLesson = { lesson ->
          initialSong = lesson.song
          currentRoute = AppRoute.HERO
        },
      )
  }
}
