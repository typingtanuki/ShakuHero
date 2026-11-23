package com.shaku.hero.ui

import androidx.compose.runtime.saveable.listSaver
import com.shaku.hero.data.ShakuhachiSong
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Shared route history and payload state for common and platform navigation hosts. */
data class AppNavigationState(
  val currentRoute: AppRoute = AppRoute.MAIN_MENU,
  val selectedPlayMode: PlayMode = PlayMode.PLAY_ALONG,
  val initialSong: ShakuhachiSong? = null,
  val initialAudioDraftId: String? = null,
  val backStack: List<AppRoute> = emptyList(),
) {
  fun navigateTo(
    route: AppRoute,
    selectedPlayMode: PlayMode = this.selectedPlayMode,
    initialSong: ShakuhachiSong? = this.initialSong,
    initialAudioDraftId: String? = this.initialAudioDraftId,
  ): AppNavigationState =
    copy(
      currentRoute = route,
      selectedPlayMode = selectedPlayMode,
      initialSong = initialSong,
      initialAudioDraftId = initialAudioDraftId,
      backStack = backStack + currentRoute,
    )

  fun back(): AppNavigationState {
    val previousRoute = backStack.lastOrNull() ?: currentRoute.defaultBackRoute()
    val nextSong =
      if (previousRoute in SONG_FLOW_ROUTES) {
        initialSong
      } else {
        null
      }
    return copy(
      currentRoute = previousRoute,
      initialSong = nextSong,
      initialAudioDraftId = if (previousRoute == AppRoute.ANNOTATION) initialAudioDraftId else null,
      backStack = if (backStack.isEmpty()) backStack else backStack.dropLast(1),
    )
  }

  private fun AppRoute.defaultBackRoute(): AppRoute =
    when (this) {
      AppRoute.MAIN_MENU -> AppRoute.MAIN_MENU
      AppRoute.PLAY_MODE_SELECTION, AppRoute.TOOLS, AppRoute.SETTINGS -> AppRoute.MAIN_MENU
      AppRoute.TUNER, AppRoute.IMPORT, AppRoute.ANNOTATION_SELECTION -> AppRoute.TOOLS
      AppRoute.ANNOTATION -> AppRoute.ANNOTATION_SELECTION
      AppRoute.HERO, AppRoute.CHALLENGE, AppRoute.BEGINNER_COURSE -> AppRoute.PLAY_MODE_SELECTION
    }

  companion object {
    private val SONG_FLOW_ROUTES =
      setOf(
        AppRoute.PLAY_MODE_SELECTION,
        AppRoute.IMPORT,
        AppRoute.ANNOTATION,
        AppRoute.HERO,
        AppRoute.CHALLENGE,
        AppRoute.BEGINNER_COURSE,
      )
  }
}

internal fun AppNavigationState.toSaveableState(): List<String> =
  listOf(
    currentRoute.name,
    selectedPlayMode.name,
    backStack.joinToString(",") { route -> route.name },
    initialSong?.let { song -> Json.encodeToString(song) }.orEmpty(),
    initialAudioDraftId.orEmpty(),
  )

internal fun restoreAppNavigationState(saved: List<String>): AppNavigationState {
  val route = AppRoute.entries.firstOrNull { candidate -> candidate.name == saved[0] } ?: return AppNavigationState()
  return AppNavigationState(
    currentRoute = route,
    selectedPlayMode = PlayMode.valueOf(saved[1]),
    backStack =
      saved[2]
        .takeIf { it.isNotEmpty() }
        ?.split(",")
        ?.mapNotNull { name -> AppRoute.entries.firstOrNull { candidate -> candidate.name == name } }
        .orEmpty(),
    initialSong = saved[3].takeIf { it.isNotEmpty() }?.let { payload -> Json.decodeFromString<ShakuhachiSong>(payload) },
    initialAudioDraftId = saved.getOrNull(4)?.takeIf { it.isNotEmpty() },
  )
}

val appNavigationStateSaver =
  listSaver<AppNavigationState, String>(
    save = { state -> state.toSaveableState() },
    restore = ::restoreAppNavigationState,
  )
