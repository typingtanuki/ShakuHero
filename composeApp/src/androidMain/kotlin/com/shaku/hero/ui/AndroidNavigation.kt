package com.shaku.hero.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.shaku.hero.ui.screens.AnnotationReviewTrialScreen
import com.shaku.hero.ui.screens.AnnotationScreen
import com.shaku.hero.ui.screens.AnnotationSongSelectionScreen
import com.shaku.hero.ui.screens.BeginnerCourseScreen
import com.shaku.hero.ui.screens.ChallengeScreen
import com.shaku.hero.ui.screens.HeroScreen
import com.shaku.hero.ui.screens.ImportScreen
import com.shaku.hero.ui.screens.PlayModeSelectionScreen
import com.shaku.hero.ui.screens.SettingsScreen
import com.shaku.hero.ui.screens.ToolsScreen
import com.shaku.hero.ui.screens.mainMenuScreen
import com.shaku.hero.ui.screens.tunerScreen
import com.shaku.hero.viewmodel.AnnotationViewModel
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

/**
 * Android-specific navigation component that handles the system back button
 */
@Composable
fun AndroidNavigation(onRequestMicrophonePermission: () -> Unit) {
  var navigationState by rememberSaveable(stateSaver = appNavigationStateSaver) {
    mutableStateOf(AppNavigationState())
  }

  val activity = LocalContext.current.findActivity()
  DisposableEffect(activity, navigationState.currentRoute) {
    val previousOrientation = activity?.requestedOrientation
    if (navigationState.currentRoute == AppRoute.ANNOTATION || navigationState.currentRoute == AppRoute.ANNOTATION_REVIEW_TRIAL) {
      activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    }
    onDispose {
      if (previousOrientation != null) activity.requestedOrientation = previousOrientation
    }
  }

  if (
    navigationState.currentRoute != AppRoute.MAIN_MENU &&
    navigationState.currentRoute != AppRoute.ANNOTATION &&
    navigationState.currentRoute != AppRoute.ANNOTATION_REVIEW_TRIAL
  ) {
    BackHandler(onBack = { navigationState = navigationState.back() })
  }

  when (navigationState.currentRoute) {
    AppRoute.MAIN_MENU ->
      mainMenuScreen(
        onNavigateToPlay = {
          navigationState =
            navigationState.navigateTo(
              AppRoute.PLAY_MODE_SELECTION,
              initialSong = null,
            )
        },
        onNavigateToTools = {
          navigationState = navigationState.navigateTo(AppRoute.TOOLS, initialSong = null)
        },
        onNavigateToSettings = {
          navigationState = navigationState.navigateTo(AppRoute.SETTINGS, initialSong = null)
        },
      )

    AppRoute.PLAY_MODE_SELECTION ->
      PlayModeSelectionScreen(
        onBack = { navigationState = navigationState.back() },
        onSelectMode = { mode ->
          val route =
            when (mode) {
              PlayMode.LISTEN, PlayMode.TRAINING, PlayMode.PLAY_ALONG -> AppRoute.HERO
              PlayMode.CHALLENGE -> AppRoute.CHALLENGE
              PlayMode.LEARN -> AppRoute.BEGINNER_COURSE
            }
          navigationState =
            navigationState.navigateTo(
              route = route,
              selectedPlayMode = mode,
            )
        },
      )

    AppRoute.TOOLS ->
      ToolsScreen(
        onBack = { navigationState = navigationState.back() },
        onOpenTuner = {
          navigationState = navigationState.navigateTo(AppRoute.TUNER, initialSong = null)
        },
        onOpenAnnotation = {
          navigationState = navigationState.navigateTo(AppRoute.ANNOTATION_SELECTION, initialSong = null)
        },
        onOpenImport = {
          navigationState = navigationState.navigateTo(AppRoute.IMPORT, initialSong = null)
        },
        onOpenReviewTrial = {
          navigationState = navigationState.navigateTo(AppRoute.ANNOTATION_REVIEW_TRIAL, initialSong = null, initialAudioDraftId = null)
        },
      )

    AppRoute.TUNER ->
      tunerScreen(
        onBack = { navigationState = navigationState.back() },
        onRequestMicrophonePermission = onRequestMicrophonePermission,
      )

    AppRoute.HERO ->
      HeroScreen(
        onBack = { navigationState = navigationState.back() },
        initialSong = navigationState.initialSong,
        mode = navigationState.selectedPlayMode,
        onRequestMicrophonePermission = onRequestMicrophonePermission,
      )

    AppRoute.CHALLENGE ->
      ChallengeScreen(
        onBack = { navigationState = navigationState.back() },
        onRequestMicrophonePermission = onRequestMicrophonePermission,
        initialSong = navigationState.initialSong,
      )

    AppRoute.SETTINGS ->
      SettingsScreen(
        onBack = { navigationState = navigationState.back() },
      )

    AppRoute.BEGINNER_COURSE ->
      BeginnerCourseScreen(
        onBack = { navigationState = navigationState.back() },
        onPracticeLesson = { lesson ->
          navigationState =
            navigationState.navigateTo(
              route = AppRoute.HERO,
              selectedPlayMode = PlayMode.PLAY_ALONG,
              initialSong = lesson.song,
            )
        },
      )

    AppRoute.IMPORT ->
      ImportScreen(
        onBack = { navigationState = navigationState.back() },
        onSongReady = { song ->
          navigationState =
            navigationState.navigateTo(
              route = AppRoute.PLAY_MODE_SELECTION,
              initialSong = song,
            )
        },
        onReviewTranscription = { draftId ->
          navigationState =
            if (draftId == null) {
              navigationState.navigateTo(
                route = AppRoute.HERO,
                selectedPlayMode = PlayMode.PLAY_ALONG,
                initialSong = null,
              )
            } else {
              navigationState.navigateTo(
                route = AppRoute.ANNOTATION,
                initialSong = null,
                initialAudioDraftId = draftId,
              )
            }
        },
      )

    AppRoute.ANNOTATION_SELECTION ->
      AnnotationSongSelectionScreen(
        onBack = { navigationState = navigationState.back() },
        onSelectSong = { song ->
          navigationState = navigationState.navigateTo(AppRoute.ANNOTATION, initialSong = song, initialAudioDraftId = null)
        },
        onResumeDraft = { draftId ->
          navigationState = navigationState.navigateTo(AppRoute.ANNOTATION, initialSong = null, initialAudioDraftId = draftId)
        },
      )

    AppRoute.ANNOTATION_REVIEW_TRIAL -> {
      val trialViewModel: AnnotationViewModel = koinViewModel(key = "annotation-review-trial")
      BackHandler(
        onBack = {
          trialViewModel.finishReviewTrial()
          navigationState = navigationState.back()
        },
      )
      AnnotationReviewTrialScreen(
        onBack = { navigationState = navigationState.back() },
        viewModel = trialViewModel,
      )
    }

    AppRoute.ANNOTATION -> {
      val annotationViewModel: AnnotationViewModel = koinViewModel()
      val coroutineScope = rememberCoroutineScope()
      BackHandler(
        onBack = {
          coroutineScope.launch {
            if (annotationViewModel.flushDraft()) navigationState = navigationState.back()
          }
        },
      )
      AnnotationScreen(
        initialSong = navigationState.initialSong,
        initialDraftId = navigationState.initialAudioDraftId,
        onBack = { navigationState = navigationState.back() },
        onUseReviewedResult = { song ->
          navigationState =
            navigationState.navigateTo(
              route = AppRoute.PLAY_MODE_SELECTION,
              selectedPlayMode = PlayMode.PLAY_ALONG,
              initialSong = song,
            )
        },
        viewModel = annotationViewModel,
      )
    }
  }
}

private tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }
