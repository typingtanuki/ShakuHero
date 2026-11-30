package com.shaku.hero.viewmodel

import com.shaku.hero.data.AnnotationReviewDecision
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals

class AnnotationSoundModelProgressTest {
  @Test
  fun progressRetryPreservesConcurrentReviewAndPlaybackChanges() {
    val firstEvent = AnnotationNoteEvent(0L, 100L, null)
    val initialState =
      AnnotationUiState(
        songs = emptyList(),
        selectedSong = null,
        notes = listOf(firstEvent),
        selectedEventIndex = 0,
        playbackPositionMs = 30L,
        isPlaying = true,
        isLoopingSpan = true,
        playbackMode = AnnotationPlaybackMode.GENERATED,
        playbackSpeed = AnnotationPlaybackSpeed.HALF,
        soundModelGenerationProgress = 0.2f,
        soundModelRenderGeneration = 7L,
      )
    val reviewedEvents =
      listOf(
        firstEvent.copy(reviewDecision = AnnotationReviewDecision.CORRECTED),
        AnnotationNoteEvent(100L, 200L, null, reviewDecision = AnnotationReviewDecision.CONFIRMED),
      )
    val editedState =
      initialState.copy(
        notes = reviewedEvents,
        selectedEventIndex = 1,
        playbackPositionMs = 155L,
        isPlaying = false,
        isLoopingSpan = false,
        playbackMode = AnnotationPlaybackMode.AUDIO,
        playbackSpeed = AnnotationPlaybackSpeed.ONE_AND_A_HALF,
      )
    val state = InterleavingMutableStateFlow(MutableStateFlow(initialState))
    state.beforeNextCompareAndSet = { state.value = editedState }

    state.publishSoundModelProgress(7L, 0.75f)

    val actual = state.value
    assertEquals(reviewedEvents, actual.notes)
    assertEquals(1, actual.selectedEventIndex)
    assertEquals(155L, actual.playbackPositionMs)
    assertEquals(false, actual.isPlaying)
    assertEquals(false, actual.isLoopingSpan)
    assertEquals(AnnotationPlaybackMode.AUDIO, actual.playbackMode)
    assertEquals(AnnotationPlaybackSpeed.ONE_AND_A_HALF, actual.playbackSpeed)
    assertEquals(0.75f, actual.soundModelGenerationProgress)
  }

  @Test
  fun cancelledGenerationCannotPublishProgressAfterReplacement() {
    val initialState =
      AnnotationUiState(
        songs = emptyList(),
        selectedSong = null,
        soundModelGenerationProgress = 0.2f,
        soundModelRenderGeneration = 7L,
      )
    val replacementState =
      initialState.copy(
        soundModelGenerationProgress = 0f,
        soundModelRenderGeneration = 8L,
      )
    val state = InterleavingMutableStateFlow(MutableStateFlow(initialState))
    state.beforeNextCompareAndSet = { state.value = replacementState }

    state.publishSoundModelProgress(7L, 0.9f)

    assertEquals(replacementState, state.value)
  }
}

@OptIn(ExperimentalCoroutinesApi::class)
private class InterleavingMutableStateFlow<T>(
  private val delegate: MutableStateFlow<T>,
) : MutableStateFlow<T> by delegate {
  var beforeNextCompareAndSet: (() -> Unit)? = null

  override fun compareAndSet(
    expect: T,
    update: T,
  ): Boolean {
    val beforeCompareAndSet = beforeNextCompareAndSet
    if (beforeCompareAndSet != null) {
      beforeNextCompareAndSet = null
      beforeCompareAndSet()
    }
    return delegate.compareAndSet(expect, update)
  }
}
