package com.shaku.hero.ui.screens

import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import com.shaku.hero.viewmodel.AnnotationNoteEvent
import com.shaku.hero.viewmodel.AnnotationPlaybackMode
import com.shaku.hero.viewmodel.AnnotationUiState
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AnnotationLaneInteractionTest {
  @Test
  fun onlyUpperHalfOfChartTargetsGeneratedAnnotations() {
    assertTrue(annotationTapTargetsGeneratedLane(0f, 160f))
    assertTrue(annotationTapTargetsGeneratedLane(79.9f, 160f))
    assertFalse(annotationTapTargetsGeneratedLane(80f, 160f))
    assertFalse(annotationTapTargetsGeneratedLane(159f, 160f))
    assertFalse(annotationTapTargetsGeneratedLane(-1f, 160f))
    assertFalse(annotationTapTargetsGeneratedLane(0f, 0f))
  }

  @Test
  fun generatedOnlyPlaybackDoesNotRequireAvailableAudioPlayer() {
    val song = ShakuhachiSong(id = "song", title = "Song", notes = emptyList())
    val state =
      AnnotationUiState(
        songs = listOf(song),
        selectedSong = song,
        durationMs = 1_000L,
        notes =
          listOf(
            AnnotationNoteEvent(
              0L,
              1_000L,
              ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 1),
            ),
          ),
      )

    assertTrue(annotationPlaybackEnabled(state.copy(playbackMode = AnnotationPlaybackMode.GENERATED)))
    assertFalse(annotationPlaybackEnabled(state.copy(playbackMode = AnnotationPlaybackMode.AUDIO)))
    assertFalse(annotationPlaybackEnabled(state.copy(playbackMode = AnnotationPlaybackMode.BOTH)))
    assertTrue(
      annotationPlaybackEnabled(
        state.copy(playbackMode = AnnotationPlaybackMode.BOTH, isAudioAvailable = true),
      ),
    )
  }
}
