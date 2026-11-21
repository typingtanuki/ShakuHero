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
  fun importedAudioDraftPayloadSurvivesStateRestoreAndClearsOnBack() {
    val state =
      AppNavigationState()
        .navigateTo(AppRoute.TOOLS, initialSong = null)
        .navigateTo(AppRoute.IMPORT, initialSong = null)
        .navigateTo(
          route = AppRoute.ANNOTATION,
          initialSong = null,
          initialAudioDraftId = "draft_local",
        )

    val restored = restoreAppNavigationState(state.toSaveableState())

    assertEquals("draft_local", restored.initialAudioDraftId)
    assertEquals(AppRoute.IMPORT, restored.back().currentRoute)
    assertNull(restored.back().initialAudioDraftId)
  }

  @Test
  fun bundledAnnotationReturnsToTheSongListAfterRestore() {
    val song = ShakuhachiSong(id = "shadows-in-the-fog", title = "Shadows", notes = emptyList())
    val state =
      AppNavigationState()
        .navigateTo(AppRoute.TOOLS)
        .navigateTo(AppRoute.ANNOTATION_SELECTION)
        .navigateTo(AppRoute.ANNOTATION, initialSong = song)
    val restored = restoreAppNavigationState(state.toSaveableState())

    assertEquals(song, restored.initialSong)
    assertEquals(AppRoute.ANNOTATION_SELECTION, restored.back().currentRoute)
    assertNull(restored.back().initialSong)
    assertEquals(AppRoute.TOOLS, restored.back().back().currentRoute)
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
