package com.shaku.hero.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.ui.screens.AnnotationScreen
import com.shaku.hero.ui.screens.BeginnerCourseScreen
import com.shaku.hero.ui.screens.ChallengeScreen
import com.shaku.hero.ui.screens.HeroScreen
import com.shaku.hero.ui.screens.ImportScreen
import com.shaku.hero.ui.screens.PlayModeSelectionScreen
import com.shaku.hero.ui.screens.SettingsScreen
import com.shaku.hero.ui.screens.ToolsScreen
import com.shaku.hero.ui.screens.mainMenuScreen
import com.shaku.hero.ui.screens.tunerScreen

/**
 * Navigation routes
 */
enum class AppRoute {
  MAIN_MENU,
  PLAY_MODE_SELECTION,
  IMPORT,
  TOOLS,
  TUNER,
  HERO,
  CHALLENGE,
  SETTINGS,
  BEGINNER_COURSE,
  ANNOTATION,
}

/**
 * Main navigation component
 */
@Composable
fun commonNavigation() {
  // Use rememberSaveable to preserve state across configuration changes
  var currentRoute by rememberSaveable { mutableStateOf(AppRoute.MAIN_MENU) }
  var initialSong by remember { mutableStateOf<ShakuhachiSong?>(null) }
  var selectedPlayMode by rememberSaveable { mutableStateOf(PlayMode.PLAY_ALONG) }

  Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
    when (currentRoute) {
      AppRoute.MAIN_MENU ->
        mainMenuScreen(
          onNavigateToPlay = {
            initialSong = null
            currentRoute = AppRoute.PLAY_MODE_SELECTION
          },
          onNavigateToTools = { currentRoute = AppRoute.TOOLS },
          onNavigateToSettings = { currentRoute = AppRoute.SETTINGS },
        )

      AppRoute.PLAY_MODE_SELECTION ->
        PlayModeSelectionScreen(
          onBack = { currentRoute = AppRoute.MAIN_MENU },
          onSelectMode = { mode ->
            when (mode) {
              PlayMode.LISTEN, PlayMode.TRAINING, PlayMode.PLAY_ALONG -> {
                selectedPlayMode = mode
                currentRoute = AppRoute.HERO
              }
              PlayMode.CHALLENGE -> currentRoute = AppRoute.CHALLENGE
              PlayMode.LEARN -> currentRoute = AppRoute.BEGINNER_COURSE
            }
          },
        )

      AppRoute.TOOLS ->
        ToolsScreen(
          onBack = { currentRoute = AppRoute.MAIN_MENU },
          onOpenTuner = { currentRoute = AppRoute.TUNER },
          onOpenAnnotation = { currentRoute = AppRoute.ANNOTATION },
          onOpenImport = { currentRoute = AppRoute.IMPORT },
        )

      AppRoute.TUNER ->
        tunerScreen(
          onBack = {
            currentRoute = AppRoute.TOOLS
          },
        )

      AppRoute.HERO ->
        HeroScreen(
          onBack = {
            initialSong = null
            currentRoute = AppRoute.PLAY_MODE_SELECTION
          },
          initialSong = initialSong,
          mode = selectedPlayMode,
        )

      AppRoute.CHALLENGE ->
        ChallengeScreen(
          onBack = {
            currentRoute = AppRoute.PLAY_MODE_SELECTION
          },
          initialSong = initialSong,
        )

      AppRoute.SETTINGS ->
        SettingsScreen(
          onBack = {
            currentRoute = AppRoute.MAIN_MENU
          },
        )

      AppRoute.BEGINNER_COURSE ->
        BeginnerCourseScreen(
          onBack = { currentRoute = AppRoute.PLAY_MODE_SELECTION },
          onPracticeLesson = { lesson ->
            selectedPlayMode = PlayMode.PLAY_ALONG
            initialSong = lesson.song
            currentRoute = AppRoute.HERO
          },
        )

      AppRoute.IMPORT ->
        ImportScreen(
          onBack = { currentRoute = AppRoute.TOOLS },
          onSongReady = { song ->
            initialSong = song
            currentRoute = AppRoute.PLAY_MODE_SELECTION
          },
          onReviewTranscription = {
            initialSong = null
            selectedPlayMode = PlayMode.PLAY_ALONG
            currentRoute = AppRoute.HERO
          },
        )

      AppRoute.ANNOTATION ->
        AnnotationScreen(
          onBack = { currentRoute = AppRoute.TOOLS },
        )
    }
  }
}
