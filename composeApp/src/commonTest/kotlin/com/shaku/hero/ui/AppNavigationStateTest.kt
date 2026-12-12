package com.shaku.hero.ui

import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.SongSource
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppNavigationStateTest {
  @Test
  fun removedRouteReturnsToMainMenuWithoutStalePayload() {
    val saved = AppNavigationState().toSaveableState().toMutableList()
    saved[0] = "ANNOTATION"
    saved.add("old-draft")

    assertEquals(AppNavigationState(), restoreAppNavigationState(saved))
  }

  @Test
  fun removedBackStackEntriesDoNotBreakBackNavigation() {
    val previous =
      AppNavigationState(
        currentRoute = AppRoute.IMPORT,
        backStack = listOf(AppRoute.MAIN_MENU, AppRoute.TOOLS),
      )
    val saved = previous.toSaveableState().toMutableList()
    saved[2] = "MAIN_MENU,ANNOTATION,ANNOTATION_SELECTION,TOOLS"

    val restored = restoreAppNavigationState(saved)
    assertEquals(listOf(AppRoute.MAIN_MENU, AppRoute.TOOLS), restored.backStack)
    assertEquals(AppRoute.TOOLS, restored.back().currentRoute)
    assertEquals(AppRoute.MAIN_MENU, restored.back().back().currentRoute)
  }

  @Test
  fun importedSongBackNavigationReturnsThroughModeSelectionAndImport() {
    val song =
      ShakuhachiSong(
        id = "imported-song",
        title = "Imported song",
        notes = emptyList(),
        source = SongSource.IMPORTED,
      )
    val playbackState =
      AppNavigationState()
        .navigateTo(AppRoute.TOOLS, initialSong = null)
        .navigateTo(AppRoute.IMPORT, initialSong = null)
        .navigateTo(AppRoute.PLAY_MODE_SELECTION, initialSong = song)
        .navigateTo(AppRoute.HERO)

    val modeSelectionState = playbackState.back()
    assertEquals(AppRoute.PLAY_MODE_SELECTION, modeSelectionState.currentRoute)
    assertEquals(song, modeSelectionState.initialSong)

    val importState = modeSelectionState.back()
    assertEquals(AppRoute.IMPORT, importState.currentRoute)
    assertEquals(song, importState.initialSong)

    val toolsState = importState.back()
    assertEquals(AppRoute.TOOLS, toolsState.currentRoute)
    assertNull(toolsState.initialSong)
  }

  @Test
  fun courseLessonReturnsToCourseAndNavigationPayloadSurvivesSaveRestore() {
    val song =
      ShakuhachiSong(
        id = "lesson-song",
        title = "Lesson",
        notes =
          listOf(
            ShakuhachiNoteWithRegister(
              ShakuhachiNote.RO,
              ShakuhachiRegister.OTSU,
              noteDuration = 4,
              measuredDurationMs = 250L,
            ),
          ),
      )
    val lessonPlaybackState =
      AppNavigationState()
        .navigateTo(AppRoute.PLAY_MODE_SELECTION)
        .navigateTo(AppRoute.BEGINNER_COURSE, selectedPlayMode = PlayMode.LEARN)
        .navigateTo(
          route = AppRoute.HERO,
          selectedPlayMode = PlayMode.PLAY_ALONG,
          initialSong = song,
        )

    val savedState = lessonPlaybackState.toSaveableState()
    val restoredState = restoreAppNavigationState(savedState)

    assertEquals(lessonPlaybackState, restoredState)
    assertEquals(AppRoute.BEGINNER_COURSE, restoredState.back().currentRoute)
    assertEquals(song, restoredState.back().initialSong)
  }
}
