package com.shaku.hero.viewmodel

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.shaku.hero.audio.AcousticPitchEstimate
import com.shaku.hero.audio.AnnotationAudioPlayer
import com.shaku.hero.audio.AudioImportPreprocessor
import com.shaku.hero.audio.AudioPreparationProfile
import com.shaku.hero.audio.GoertzelNoteDetector
import com.shaku.hero.audio.PitchContourPoint
import com.shaku.hero.audio.PitchIdentityAlternative
import com.shaku.hero.audio.SampleClockTonePlayer
import com.shaku.hero.audio.TempoDetector
import com.shaku.hero.audio.TonePlaybackEvent
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.audio.TranscriptionLengthMode
import com.shaku.hero.data.AnnotationDraftEvent
import com.shaku.hero.data.AnnotationDraftSource
import com.shaku.hero.data.AnnotationDraftStorage
import com.shaku.hero.data.AnnotationReviewDecision
import com.shaku.hero.data.AudioAnnotationDraft
import com.shaku.hero.data.AudioChannelSelection
import com.shaku.hero.data.AudioFileReader
import com.shaku.hero.data.AudioStreamInfo
import com.shaku.hero.data.InMemoryAppPreferences
import com.shaku.hero.data.InMemorySavedSongStorage
import com.shaku.hero.data.InMemorySongShareService
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiResourceReader
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.NoteExpressionPoint
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.ShakuhachiSongDatabase
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import com.shaku.hero.ui.screens.AnnotationScreen
import com.shaku.hero.ui.screens.AnnotationSongSelectionScreen
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AnnotationPlaybackReadinessTest {
  @Test
  fun playbackBecomesAvailableWhenPlayerPreparesBeforeAnalysis() =
    runBlocking {
      val player = FakeAnnotationAudioPlayer()
      val viewModel = createViewModel(player)

      try {
        player.completePreparation()
        awaitAnalysis(viewModel)

        assertTrue(viewModel.uiState.value.isAudioAvailable)
        assertFalse(viewModel.uiState.value.isPreparing)
        viewModel.startPlayback()
        assertEquals(1, player.playCount)
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun playbackBecomesAvailableWhenAnalysisFinishesBeforePlayerPreparation() =
    runBlocking {
      val player = FakeAnnotationAudioPlayer()
      val viewModel = createViewModel(player)

      try {
        awaitAnalysis(viewModel)
        assertFalse(viewModel.uiState.value.isAudioAvailable)
        assertTrue(viewModel.uiState.value.isPreparing)

        player.completePreparation()

        assertTrue(viewModel.uiState.value.isAudioAvailable)
        assertFalse(viewModel.uiState.value.isPreparing)
        viewModel.startPlayback()
        assertEquals(1, player.playCount)
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun selectingUnknownReviewSampleDoesNotOpenRecording() =
    runBlocking {
      val player = FakeAnnotationAudioPlayer()
      val viewModel = createViewModel(player, openInitialRecording = false)

      try {
        viewModel.selectSong(
          ShakuhachiSong(
            id = "bad-transcription-review-04",
            title = "Review 04",
            notes = emptyList(),
          ),
        )
        assertNull(viewModel.uiState.value.selectedSong)
        assertNull(player.preparedAudioPath)
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun generatedOnlyPlaybackUsesTheTimelineClockAndLoadsPreciseAnnotations() =
    runBlocking {
      val player = FakeAnnotationAudioPlayer()
      val viewModel = createViewModel(player)

      try {
        awaitAnalysis(viewModel)
        val state = viewModel.uiState.value
        val song = checkNotNull(state.selectedSong)
        val events =
          listOf(
            AnnotationNoteEvent(
              123L,
              state.durationMs,
              ShakuhachiNoteWithRegister(
                note = ShakuhachiNote.RO,
                register = ShakuhachiRegister.OTSU,
                noteDuration = 2,
                measuredDurationMs = state.durationMs - 123L,
              ),
            ),
          )
        val text = AnnotationTextCodec.format(song.id, state.shakuhachiLength, state.durationMs, events)

        assertNull(viewModel.loadAnnotations(text))
        assertEquals(events, viewModel.uiState.value.notes)
        viewModel.setPlaybackMode(AnnotationPlaybackMode.GENERATED)
        viewModel.seekTo(333L)
        assertEquals(333L, viewModel.uiState.value.playbackPositionMs)
        assertEquals(0L, player.seekPositionMs)
        viewModel.startPlayback()
        delay(80L)

        assertTrue(viewModel.uiState.value.isPlaying)
        assertTrue(viewModel.uiState.value.playbackPositionMs > 0L)
        assertEquals(0, player.playCount)
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun generatedPlaybackReportsUnavailableToneOutput() =
    runBlocking {
      val event = draftEvent().copy(startMs = 0L, endMs = 300L)
      val storage = InMemoryAnnotationDraftStorage(listOf(importedDraft(500L, listOf(event), listOf(event))))
      val tonePlayer =
        BoundedSampleClockTonePlayer(
          queueCapacity = 4,
          prepareResult = Result.failure(IllegalStateException("Device unavailable")),
        )
      val viewModel = createViewModel(FakeAnnotationAudioPlayer(), storage, tonePlayer = tonePlayer)

      try {
        awaitAnalysis(viewModel)
        viewModel.setPlaybackMode(AnnotationPlaybackMode.GENERATED)
        viewModel.startPlayback()

        assertFalse(viewModel.uiState.value.isPlaying)
        assertTrue(
          viewModel.uiState.value.status
            ?.contains("speaker or headphones") == true,
        )
        assertTrue(tonePlayer.scheduledEvents.isEmpty())
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun generatedPlaybackWaitsForToneOutputWithoutBlockingCaller() =
    runBlocking {
      val event = draftEvent().copy(startMs = 0L, endMs = 300L)
      val storage = InMemoryAnnotationDraftStorage(listOf(importedDraft(500L, listOf(event), listOf(event))))
      val preparation = CompletableDeferred<Result<Unit>>()
      val tonePlayer =
        BoundedSampleClockTonePlayer(
          queueCapacity = 4,
          prepareGate = preparation,
        )
      val viewModel = createViewModel(FakeAnnotationAudioPlayer(), storage, tonePlayer = tonePlayer)

      try {
        awaitAnalysis(viewModel)
        viewModel.setPlaybackMode(AnnotationPlaybackMode.GENERATED)
        viewModel.startPlayback()

        assertFalse(viewModel.uiState.value.isPlaying)
        assertTrue(tonePlayer.scheduledEvents.isEmpty())
        preparation.complete(Result.success(Unit))
        withTimeout(1_000) {
          while (!viewModel.uiState.value.isPlaying || tonePlayer.scheduledEvents.isEmpty()) delay(5)
        }
        assertTrue(tonePlayer.scheduledEvents.isNotEmpty())
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun generatedPlaybackMarksAdjacentSamePitchEventsAsRepeatedArticulations() =
    runBlocking {
      val first = draftEvent().copy(startMs = 0L, endMs = 300L)
      val second = draftEvent().copy(startMs = 300L, endMs = 600L)
      val storage = InMemoryAnnotationDraftStorage(listOf(importedDraft(1_000L, listOf(first, second), listOf(first, second))))
      val articulations = mutableListOf<Boolean>()
      val viewModel =
        createViewModel(
          FakeAnnotationAudioPlayer(),
          storage,
          onRepeatArticulation = { repeated -> articulations.add(repeated) },
        )
      try {
        awaitAnalysis(viewModel)
        viewModel.setPlaybackMode(AnnotationPlaybackMode.GENERATED)
        viewModel.startPlayback()
        assertEquals(listOf(false), articulations)

        viewModel.seekTo(300L)
        assertEquals(listOf(false, true), articulations)
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun generatedPlaybackQueuesLargeTimelinesIncrementally() =
    runBlocking {
      val events =
        List(5) { index ->
          draftEvent().copy(startMs = index * 100L, endMs = (index + 1) * 100L)
        }
      val storage = InMemoryAnnotationDraftStorage(listOf(importedDraft(500L, events, events)))
      val tonePlayer = BoundedSampleClockTonePlayer(queueCapacity = 2)
      val viewModel = createViewModel(FakeAnnotationAudioPlayer(), storage, tonePlayer = tonePlayer)

      try {
        awaitAnalysis(viewModel)
        viewModel.setPlaybackMode(AnnotationPlaybackMode.GENERATED)
        viewModel.startPlayback()
        assertEquals(2, tonePlayer.scheduledEvents.size)

        tonePlayer.advanceTo(100L)
        withTimeout(1_000) {
          while (tonePlayer.scheduledEvents.size < 4) delay(10)
        }
        assertEquals(4, tonePlayer.scheduledEvents.size)
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun editingNotesDuringGeneratedPlaybackReschedulesTheEditedTimeline() =
    runBlocking {
      val events = listOf(draftEvent().copy(startMs = 0L, endMs = 300L), draftEvent().copy(startMs = 300L, endMs = 600L))
      val storage = InMemoryAnnotationDraftStorage(listOf(importedDraft(1_000L, events, events)))
      val tonePlayer = BoundedSampleClockTonePlayer(queueCapacity = 4)
      val viewModel = createViewModel(FakeAnnotationAudioPlayer(), storage, tonePlayer = tonePlayer)

      try {
        awaitAnalysis(viewModel)
        viewModel.setPlaybackMode(AnnotationPlaybackMode.GENERATED)
        viewModel.startPlayback()
        val original = tonePlayer.scheduledEvents.first() as TonePlaybackEvent.Note

        viewModel.changeNote(0, ShakuhachiNote.RI, ShakuhachiRegister.OTSU)

        assertEquals(4, tonePlayer.scheduledEvents.size)
        val updated = tonePlayer.scheduledEvents[2] as TonePlaybackEvent.Note
        assertTrue(updated.generation != original.generation)
        assertTrue(updated.frequency != original.frequency)
      } finally {
        viewModel.onScreenExited()
      }
    }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun reviewQueueOffersAccessiblePlaybackModesAndToneOnlySeeking() =
    runComposeUiTest {
      val events = listOf(draftEvent(), draftEvent().copy(startMs = 500L, endMs = 800L))
      val player = FakeAnnotationAudioPlayer()
      val storage =
        InMemoryAnnotationDraftStorage(
          listOf(importedDraft(durationMs = 1_000L, generated = events, reviewed = events)),
        )
      val viewModel = createViewModel(player, storage, SilentAudioFileReader(1_000L))
      val largeTextDensity = Density(density.density, 1.5f)

      try {
        setContent {
          CompositionLocalProvider(LocalDensity provides largeTextDensity) {
            MaterialTheme {
              Box(Modifier.size(720.dp, 520.dp)) {
                AnnotationScreen(onBack = {}, viewModel = viewModel)
              }
            }
          }
        }
        waitUntil(timeoutMillis = 15_000L) {
          val state = viewModel.uiState.value
          state.spectrogram != null && state.analysisStage == null && !state.isTranscriptionPreparing
        }
        assertFalse(viewModel.uiState.value.isAudioAvailable)
        val state = viewModel.uiState.value
        val song = checkNotNull(state.selectedSong)
        val timelineText =
          AnnotationTextCodec.format(
            song.id,
            state.shakuhachiLength,
            state.durationMs,
            events.map(::noteEvent),
          )
        assertNull(viewModel.loadAnnotations(timelineText))

        onNodeWithText("Hide controls").performClick()
        onNodeWithText("Show controls").performClick()
        val nextButton = onNodeWithContentDescription("Next event after", substring = true)
        nextButton.performScrollTo()
        nextButton.performSemanticsAction(SemanticsActions.RequestFocus) { requestFocus ->
          assertTrue(requestFocus())
        }
        nextButton.performKeyInput { pressKey(Key.Enter) }
        assertEquals(1, viewModel.uiState.value.selectedEventIndex)

        onNodeWithText("Review queue", substring = true).performScrollTo().performClick()
        onNodeWithText("Playback mode: Audio only").assertExists()
        onNodeWithText("Show every event").performClick()
        onNodeWithContentDescription("Play source audio for event 1").assertExists()
        onNodeWithContentDescription("Compare source audio and reviewed notes for event 1").assertExists()
        onNodeWithContentDescription("Play reviewed notes for event 1").performScrollTo().performClick()
        assertEquals(AnnotationPlaybackMode.GENERATED, viewModel.uiState.value.playbackMode)
        assertTrue(viewModel.uiState.value.isPlaying)
        onNodeWithText("Playback mode: Generated only").assertExists()

        onNodeWithText("Close").performClick()
        runOnIdle { viewModel.pausePlayback() }
        onNodeWithContentDescription("Seek annotation position")
          .performScrollTo()
          .performSemanticsAction(SemanticsActions.SetProgress) { setProgress ->
            assertTrue(setProgress(700f))
          }
        assertEquals(700L, viewModel.uiState.value.playbackPositionMs)
        assertEquals(0L, player.seekPositionMs)
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun gotAnnotationPlaybackUsesHumanScoreAlongsideSourceAudio() =
    runBlocking {
      val player = FakeAnnotationAudioPlayer()
      var tonePlayCount = 0
      val viewModel =
        createViewModel(
          player,
          audioFileReader = SilentAudioFileReader(120_000L),
          onTonePlayed = { tonePlayCount++ },
        )

      try {
        awaitAnalysis(viewModel)
        val initialState = viewModel.uiState.value
        val song = initialState.songs.first { candidate -> candidate.id == "sun-warm-embrace" }
        if (initialState.selectedSong?.id != song.id) {
          viewModel.selectSong(song)
          awaitAnalysis(viewModel)
        }
        withContext(Dispatchers.Main) {
          player.completePreparation()
          val state = viewModel.uiState.value
          assertEquals(1_500L, state.humanReferenceEvents.first().startMs)
          assertTrue(state.humanReferenceEvents.any { event -> event.startMs == 61_100L && event.note != null })

          assertEquals(AnnotationPlaybackMode.AUDIO_HUMAN, state.playbackMode)
          viewModel.seekTo(1_500L)
          viewModel.startPlayback()
          assertEquals(1, player.playCount)
          assertEquals(1, tonePlayCount)

          viewModel.pausePlayback()
          viewModel.seekTo(61_100L)
          viewModel.startPlayback()

          assertEquals(2, player.playCount)
          assertTrue(tonePlayCount >= 2)
        }
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun switchingTracksUsesTheSelectedNotationAndPreservesTheSourceClock() =
    runBlocking {
      val player = FakeAnnotationAudioPlayer()
      val tones = mutableListOf<Float>()
      val viewModel =
        createViewModel(
          player,
          audioFileReader = SilentAudioFileReader(120_000L),
          onTone = { frequency, _ -> tones.add(frequency) },
        )
      try {
        awaitAnalysis(viewModel)
        val songs = viewModel.uiState.value.songs
        val song = songs.first { candidate -> candidate.id == "sun-warm-embrace" }
        viewModel.selectSong(song)
        awaitAnalysis(viewModel)
        withContext(Dispatchers.Main) {
          player.completePreparation()
          val state = viewModel.uiState.value
          val humanNote = checkNotNull(state.humanReferenceEvents.first().note)
          val generatedNote =
            ShakuhachiNoteWithRegister(
              if (humanNote.note == ShakuhachiNote.RO) ShakuhachiNote.CHI else ShakuhachiNote.RO,
              ShakuhachiRegister.OTSU,
              1,
            )
          val events = listOf(AnnotationNoteEvent(0L, state.durationMs, generatedNote))
          assertNull(viewModel.loadAnnotations(AnnotationTextCodec.format(song.id, state.shakuhachiLength, state.durationMs, events)))
          val pitches = ShakuhachiPitchDatabase.getPitchesWithRegister(state.shakuhachiLength)
          val humanHz = pitches.first { pitch -> pitch.note == humanNote.note && pitch.register == humanNote.register }.frequency
          val generatedHz =
            pitches.first { pitch -> pitch.note == generatedNote.note && pitch.register == generatedNote.register }.frequency

          viewModel.seekTo(1_500L)
          viewModel.startPlayback()
          assertEquals(humanHz, tones.last())
          assertEquals(1, player.playCount)
          player.seekTo(1_600L)
          viewModel.setPlaybackMode(AnnotationPlaybackMode.GENERATED)
          assertEquals(1_600L, viewModel.uiState.value.playbackPositionMs)
          assertEquals(generatedHz, tones.last())
          assertEquals(1, player.playCount)
          viewModel.setPlaybackMode(AnnotationPlaybackMode.HUMAN)
          assertEquals(humanHz, tones.last())
          assertEquals(1, player.playCount)
          viewModel.setPlaybackMode(AnnotationPlaybackMode.AUDIO_GENERATED)
          assertEquals(generatedHz, tones.last())
          assertEquals(2, player.playCount)
          viewModel.setPlaybackMode(AnnotationPlaybackMode.AUDIO_HUMAN)
          assertEquals(humanHz, tones.last())
          assertEquals(3, player.playCount)
          val toneCount = tones.size
          viewModel.setPlaybackMode(AnnotationPlaybackMode.AUDIO)
          assertEquals(toneCount, tones.size)
          assertEquals(4, player.playCount)
          assertTrue(viewModel.uiState.value.isPlaying)
        }
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun resumesImportedDraftAndPersistsEditsWithoutReplacingGeneratedEvents() =
    runBlocking {
      val player = FakeAnnotationAudioPlayer()
      val estimate =
        AcousticPitchEstimate(
          medianFrequencyHz = 440f,
          pitchTableAlternatives =
            listOf(
              PitchIdentityAlternative(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 440f, 0f),
            ),
        )
      val event = draftEvent().copy(acousticPitchEstimate = estimate)
      val contour = listOf(PitchContourPoint(250.0, 440f, 0.9f))
      val storage =
        InMemoryAnnotationDraftStorage(
          listOf(
            importedDraft(
              durationMs = 1_000L,
              generated = listOf(event),
              reviewed = listOf(event),
            ).copy(pitchContour = contour),
          ),
        )
      val viewModel = createViewModel(player, storage)

      try {
        awaitAnalysis(viewModel)

        assertTrue(viewModel.uiState.value.isLocalAudioDraft)
        assertFalse(viewModel.uiState.value.hasDraftDurationMismatch)
        assertEquals("/private/audio.wav", player.preparedAudioPath)
        assertEquals(listOf(noteEvent(event)), viewModel.uiState.value.notes)
        assertEquals(contour, viewModel.uiState.value.pitchContour)

        assertTrue(viewModel.setEventBounds(0, 130L, 390L))
        val resizedNotes = viewModel.uiState.value.notes
        assertEquals(1, resizedNotes.size)
        assertEquals(null, resizedNotes[0].acousticPitchEstimate)
        viewModel.changeNote(0, ShakuhachiNote.CHI, ShakuhachiRegister.OTSU)
        withTimeout(1_000) {
          while (
            storage
              .load("draft_resume")
              ?.reviewedEvents
              ?.singleOrNull()
              ?.let { savedEvent ->
                savedEvent.note?.note == ShakuhachiNote.CHI && savedEvent.acousticPitchEstimate == null
              } != true
          ) {
            delay(5)
          }
        }

        val savedDraft = checkNotNull(storage.load("draft_resume"))
        assertEquals(listOf(event), savedDraft.generatedEvents)
        assertEquals(contour, savedDraft.pitchContour)
        assertNull(savedDraft.reviewedEvents.single().acousticPitchEstimate)
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun undoAndRedoRestoreReviewedTimelineAndSelectionExactly() =
    runBlocking {
      val first = draftEvent()
      val second =
        AnnotationDraftEvent(
          startMs = 600L,
          endMs = 750L,
          note = ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2),
        )
      val storage =
        InMemoryAnnotationDraftStorage(
          listOf(importedDraft(durationMs = 1_000L, generated = listOf(first, second), reviewed = listOf(first, second))),
        )
      val viewModel = createViewModel(FakeAnnotationAudioPlayer(), storage)

      fun eventAt(index: Int) = viewModel.uiState.value.notes[index]

      try {
        awaitAnalysis(viewModel)
        viewModel.selectEvent(1)
        assertTrue(viewModel.setEventBounds(1, 610L, 740L))
        assertTrue(viewModel.markEventAsRest(1))
        assertNull(eventAt(1).note)

        assertTrue(viewModel.undo())
        assertEquals(610L, eventAt(1).startMs)
        assertEquals(ShakuhachiNote.CHI, eventAt(1).note?.note)
        assertTrue(viewModel.undo())
        assertEquals(second.startMs, eventAt(1).startMs)
        assertEquals(second.endMs, eventAt(1).endMs)
        assertEquals(1, viewModel.uiState.value.selectedEventIndex)
        assertTrue(viewModel.redo())
        assertEquals(610L, eventAt(1).startMs)
        assertTrue(viewModel.redo())
        assertNull(eventAt(1).note)
        assertTrue(viewModel.flushDraft())
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun focusedPlaybackIncludesContextAndStopsAtSelectedRangeEnd() =
    runBlocking {
      val player = FakeAnnotationAudioPlayer()
      val event = draftEvent()
      val storage =
        InMemoryAnnotationDraftStorage(
          listOf(importedDraft(durationMs = 1_000L, generated = listOf(event), reviewed = listOf(event))),
        )
      val viewModel = createViewModel(player, storage)

      try {
        awaitAnalysis(viewModel)
        viewModel.setPlaybackMode(AnnotationPlaybackMode.GENERATED)

        assertTrue(viewModel.playSelectedEventWithContext(0, contextMs = 50L))
        assertEquals(70L, viewModel.uiState.value.playbackPositionMs)
        assertEquals(0L, player.seekPositionMs)
        withTimeout(1_500) {
          while (viewModel.uiState.value.isPlaying) delay(10L)
        }
        assertEquals(450L, viewModel.uiState.value.playbackPositionMs)
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun sourceSpanLoopsWithContextUntilTheUserSeeks() =
    runBlocking {
      val player = FakeAnnotationAudioPlayer()
      val event = draftEvent()
      val storage =
        InMemoryAnnotationDraftStorage(
          listOf(importedDraft(durationMs = 1_000L, generated = listOf(event), reviewed = listOf(event))),
        )
      val viewModel = createViewModel(player, storage)

      try {
        awaitAnalysis(viewModel)
        player.completePreparation()
        assertTrue(viewModel.playSelectedEventWithContext(0, contextMs = 50L, loop = true))
        assertEquals(70L, player.seekPositionMs)

        repeat(2) {
          player.seekTo(450L)
          withTimeout(1_500L) {
            while (viewModel.uiState.value.playbackPositionMs != 70L || player.seekPositionMs != 70L) delay(10L)
          }
          assertTrue(viewModel.uiState.value.isPlaying)
        }

        viewModel.seekTo(700L)
        assertFalse(viewModel.uiState.value.isLoopingSpan)
        player.seekTo(1_000L)
        withTimeout(1_500L) {
          while (viewModel.uiState.value.isPlaying) delay(10L)
        }
        assertEquals(1_000L, viewModel.uiState.value.playbackPositionMs)
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun playheadSplitAndUndoPreserveExactBoundsAndSelection() =
    runBlocking {
      val event = draftEvent()
      val storage =
        InMemoryAnnotationDraftStorage(
          listOf(importedDraft(durationMs = 1_000L, generated = listOf(event), reviewed = listOf(event))),
        )
      val viewModel = createViewModel(FakeAnnotationAudioPlayer(), storage)

      try {
        awaitAnalysis(viewModel)
        viewModel.selectEvent(0)
        viewModel.seekTo(140L)
        assertFalse(viewModel.splitSelectedEventAtPlayhead(0))
        assertFalse(viewModel.uiState.value.canUndo)

        viewModel.seekTo(281L)
        assertTrue(viewModel.splitSelectedEventAtPlayhead(0))
        val split = viewModel.uiState.value
        assertEquals(listOf(120L to 281L, 281L to 400L), split.notes.map { it.startMs to it.endMs })
        assertEquals(listOf(event.note?.note, event.note?.note), split.notes.map { it.note?.note })
        assertEquals(1, split.selectedEventIndex)
        assertTrue(viewModel.undo())
        assertEquals(listOf(noteEvent(event)), viewModel.uiState.value.notes)
        assertEquals(0, viewModel.uiState.value.selectedEventIndex)
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun reviewedResultPreservesMeasuredNoteAndRestIntervals() =
    runBlocking {
      val first = draftEvent()
      val second =
        AnnotationDraftEvent(
          startMs = 600L,
          endMs = 750L,
          note = ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2),
        )
      val storage =
        InMemoryAnnotationDraftStorage(
          listOf(importedDraft(durationMs = 1_000L, generated = listOf(first, second), reviewed = listOf(first, second))),
        )
      val viewModel = createViewModel(FakeAnnotationAudioPlayer(), storage)

      try {
        awaitAnalysis(viewModel)
        viewModel.changeNote(0, ShakuhachiNote.CHI, ShakuhachiRegister.OTSU)
        assertTrue(viewModel.flushDraft())
        assertEquals(
          ShakuhachiNote.CHI,
          storage
            .load("draft_resume")
            ?.reviewedEvents
            ?.first()
            ?.note
            ?.note,
        )
        val song = checkNotNull(viewModel.useReviewedResult())

        assertEquals("draft_resume", song.id)
        assertEquals(listOf(120L, 280L, 200L, 150L, 250L), song.notes.map { note -> note.measuredDurationMs })
        val expectedStartMs = listOf(0L, 120L, 400L, 600L, 750L)
        var playbackPositionMs = 0L
        var startInSixteenths = 0.0
        song.notes.forEachIndexed { index, note ->
          assertEquals(expectedStartMs[index], playbackPositionMs)
          val durationMs =
            song.durationMsAt(
              startInSixteenths,
              song.noteDurationInSixteenths(index),
              80f,
              note.measuredDurationMs,
            )
          assertEquals(note.measuredDurationMs, durationMs)
          playbackPositionMs += durationMs
          startInSixteenths += song.noteDurationInSixteenths(index)
        }
        assertEquals(1_000L, playbackPositionMs)
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun generatedSongBpmChangesSongGridWithoutRetimingReviewedEvents() =
    runBlocking {
      val storage = InMemoryAnnotationDraftStorage(listOf(importedDraft(1_000L, listOf(draftEvent()), listOf(draftEvent()))))
      val viewModel = createViewModel(FakeAnnotationAudioPlayer(), storage)

      try {
        awaitAnalysis(viewModel)
        val originalEvents = viewModel.uiState.value.notes
        assertEquals(180, viewModel.uiState.value.sourceAudioBpm)
        assertEquals(0.21f, viewModel.uiState.value.sourceTempoConfidence)

        assertTrue(viewModel.setGeneratedSongBpm(100))
        assertEquals(originalEvents, viewModel.uiState.value.notes)
        val reviewedSong = checkNotNull(viewModel.useReviewedResult())
        assertEquals(100f, reviewedSong.initialTempoBpm)
        val reviewedNote = reviewedSong.notes.first { note -> note.note == ShakuhachiNote.RO }
        assertEquals(2, reviewedNote.noteDuration)
        assertEquals(280L, reviewedNote.measuredDurationMs)
        assertFalse(viewModel.setGeneratedSongBpm(121))
        assertEquals(100, viewModel.uiState.value.generatedSongBpm)

        withTimeout(1_000) {
          while (storage.load("draft_resume")?.generatedSongBpm != 100) {
            delay(5)
          }
        }
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun importedLengthReanalysisKeepsRawTempoAndGeneratedBpm() =
    runBlocking {
      val sampleRate = 16_000
      val durationMs = 8_000L
      val beatSamples = sampleRate / 2
      val pulseSamples = sampleRate / 10
      val rawSamples =
        FloatArray(sampleRate * 8) { sampleIndex ->
          val highPulse =
            if (sampleIndex % beatSamples < pulseSamples) {
              0.12 * sin(2.0 * PI * 440.0 * sampleIndex / sampleRate)
            } else {
              0.0
            }
          val lowPulse =
            if (sampleIndex % sampleRate < pulseSamples) {
              0.25 * sin(2.0 * PI * 10.0 * sampleIndex / sampleRate)
            } else {
              0.0
            }
          (highPulse + lowPulse).toFloat()
        }
      val rawTempoEstimate = checkNotNull(TempoDetector.detect(rawSamples, sampleRate))
      val conditionedSamples = rawSamples.copyOf()
      AudioImportPreprocessor.processInPlace(
        samples = conditionedSamples,
        sampleRate = sampleRate,
        profile = AudioPreparationProfile.ANNOTATION_V1,
      )
      val conditionedTempoEstimate = checkNotNull(TempoDetector.detect(conditionedSamples, sampleRate))
      assertTrue(
        rawTempoEstimate.bpm != conditionedTempoEstimate.bpm,
        "Raw and conditioned inputs must produce different tempo estimates.",
      )

      val audioFileReader =
        object : AudioFileReader {
          override fun streamAudioFile(
            path: String,
            onInfo: (AudioStreamInfo) -> Unit,
            onSamples: (FloatArray) -> Unit,
            channelSelection: AudioChannelSelection,
          ) {
            onInfo(AudioStreamInfo(sampleRate = sampleRate, channels = 1, durationMs = durationMs))
            onSamples(rawSamples.copyOf())
          }
        }
      val importedDraft =
        importedDraft(
          durationMs = durationMs,
          generated = emptyList(),
          reviewed = emptyList(),
        ).copy(sourceAudioBpm = null, sourceTempoConfidence = null)
      val storage = InMemoryAnnotationDraftStorage(listOf(importedDraft))
      val viewModel = createViewModel(FakeAnnotationAudioPlayer(), storage, audioFileReader)

      try {
        awaitReviewReady(viewModel)
        assertEquals(rawTempoEstimate.bpm, viewModel.uiState.value.sourceAudioBpm)
        assertEquals(rawTempoEstimate.confidence, viewModel.uiState.value.sourceTempoConfidence)
        assertTrue(viewModel.setGeneratedSongBpm(100))

        val currentLength = viewModel.uiState.value.shakuhachiLength
        val nextLength = ShakuhachiPitchDatabase.getAllLengths().first { length -> length != currentLength }
        viewModel.setShakuhachiLength(nextLength)
        awaitReviewReady(viewModel)

        val updatedState = viewModel.uiState.value
        assertEquals(nextLength, updatedState.shakuhachiLength)
        assertEquals(rawTempoEstimate.bpm, updatedState.sourceAudioBpm)
        assertEquals(rawTempoEstimate.confidence, updatedState.sourceTempoConfidence)
        assertEquals(100, updatedState.generatedSongBpm)
        assertTrue(viewModel.flushDraft())
        val savedDraft = checkNotNull(storage.load("draft_resume"))
        assertEquals(rawTempoEstimate.bpm, savedDraft.sourceAudioBpm)
        assertEquals(rawTempoEstimate.confidence, savedDraft.sourceTempoConfidence)
        assertEquals(100, savedDraft.generatedSongBpm)
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun reviewedRampKeepsItsMeasuredDurationWhenFortyBpmRequiresShortNotation() =
    runBlocking {
      val rampedEvent =
        AnnotationDraftEvent(
          startMs = 120L,
          endMs = 870L,
          note =
            ShakuhachiNoteWithRegister(
              ShakuhachiNote.RO,
              ShakuhachiRegister.OTSU,
              noteDuration = 4,
              volumeFadeCount = 2,
            ),
        )
      val storage = InMemoryAnnotationDraftStorage(listOf(importedDraft(1_000L, listOf(rampedEvent), listOf(rampedEvent))))
      val viewModel = createViewModel(FakeAnnotationAudioPlayer(), storage)

      try {
        awaitAnalysis(viewModel)
        assertTrue(viewModel.setGeneratedSongBpm(40))

        val reviewedNote =
          checkNotNull(viewModel.useReviewedResult())
            .notes
            .single { note -> note.note == ShakuhachiNote.RO }

        assertEquals(2, reviewedNote.noteDuration)
        assertEquals(750L, reviewedNote.measuredDurationMs)
        assertEquals(1f, reviewedNote.volume)
        assertEquals(0.5f, reviewedNote.endVolume)
        assertEquals(0, reviewedNote.volumeFadeCount)
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun sourceDurationMismatchProtectsExistingReviewFromEdits() =
    runBlocking {
      val event = draftEvent()
      val storage =
        InMemoryAnnotationDraftStorage(
          listOf(importedDraft(durationMs = 900L, generated = listOf(event), reviewed = listOf(event))),
        )
      val viewModel = createViewModel(FakeAnnotationAudioPlayer(), storage)

      try {
        awaitAnalysis(viewModel)

        assertTrue(viewModel.uiState.value.hasDraftDurationMismatch)
        assertTrue(
          viewModel
            .uiState
            .value
            .status
            .orEmpty()
            .contains("Existing draft is protected"),
        )
        assertEquals(listOf(noteEvent(event)), viewModel.uiState.value.notes)
        assertNull(viewModel.useReviewedResult())
        viewModel.changeNote(0, ShakuhachiNote.CHI, ShakuhachiRegister.OTSU)
        viewModel.setShakuhachiLength(ShakuhachiLength.L_1_6)

        assertEquals(listOf(event), storage.load("draft_resume")?.reviewedEvents)
        assertEquals(900L, storage.load("draft_resume")?.durationMs)
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun changingLengthForBundledGotRecordingPreservesCorrectedTimelinePerLength() =
    runBlocking {
      val viewModel =
        createViewModel(
          FakeAnnotationAudioPlayer(),
          audioFileReader = SilentAudioFileReader(120_000L),
          openInitialRecording = false,
        )
      try {
        val songs = viewModel.uiState.value.songs
        val song = songs.first { candidate -> candidate.id == "sun-warm-embrace" }
        viewModel.selectSong(song)
        awaitReviewReady(viewModel)
        val state = viewModel.uiState.value
        val originalLength = state.shakuhachiLength
        val annotatedEvent =
          AnnotationNoteEvent(
            1_000L,
            2_000L,
            ShakuhachiNoteWithRegister(
              note = ShakuhachiNote.RO,
              register = ShakuhachiRegister.KAN,
              noteDuration = 4,
              measuredDurationMs = 1_000L,
            ),
          )
        val text = AnnotationTextCodec.format(song.id, originalLength, state.durationMs, listOf(annotatedEvent))

        assertNull(viewModel.loadAnnotations(text))
        viewModel.changeNote(0, ShakuhachiNote.CHI, ShakuhachiRegister.OTSU)
        val correctedTimeline = viewModel.uiState.value.notes
        val availableLengths = ShakuhachiPitchDatabase.getAllLengths()
        val otherLength = availableLengths.first { candidate -> candidate != originalLength }

        viewModel.setShakuhachiLength(otherLength)
        awaitReviewReady(viewModel)

        assertEquals(otherLength, viewModel.uiState.value.shakuhachiLength)
        val lengthChangeStatus = viewModel.uiState.value.status
        assertTrue(lengthChangeStatus != null && lengthChangeStatus.contains("saved; select that length"))

        viewModel.setShakuhachiLength(originalLength)

        assertEquals(correctedTimeline, viewModel.uiState.value.notes)
        assertEquals(
          "Restored your saved ${originalLength.value}-shaku timeline.",
          viewModel.uiState.value.status,
        )
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun changingBothTrackSpeedReplaysTheRemainingToneAtTheCurrentSourcePositionWithoutPitchShift() =
    runBlocking {
      val player = FakeAnnotationAudioPlayer()
      val event = draftEvent()
      val storage = InMemoryAnnotationDraftStorage(listOf(importedDraft(1_000L, listOf(event), listOf(event))))
      val tones = mutableListOf<Pair<Float, Long>>()
      val viewModel = createViewModel(player, storage, onTone = { frequency, durationMs -> tones.add(frequency to durationMs) })

      try {
        awaitAnalysis(viewModel)
        player.completePreparation()
        viewModel.setPlaybackMode(AnnotationPlaybackMode.AUDIO_GENERATED)
        viewModel.seekTo(150L)
        viewModel.startPlayback()
        val originalTone = tones.single()
        assertEquals(250L, originalTone.second)

        player.seekTo(200L)
        viewModel.setPlaybackSpeed(AnnotationPlaybackSpeed.HALF)
        assertEquals(0.5f, player.speed)
        assertEquals(1, player.playCount)
        assertEquals(200L, viewModel.uiState.value.playbackPositionMs)
        assertEquals(originalTone.first to 400L, tones.last())
        assertEquals(listOf(noteEvent(event)), viewModel.uiState.value.notes)
        assertEquals(80, viewModel.uiState.value.generatedSongBpm)

        viewModel.pausePlayback()
        viewModel.setPlaybackSpeed(AnnotationPlaybackSpeed.ONE_AND_A_HALF)
        assertEquals(1.5f, player.speed)
        assertEquals(1, player.playCount)
        assertFalse(viewModel.uiState.value.isPlaying)
      } finally {
        viewModel.onScreenExited()
      }
    }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun annotationSpeedPickerChangesPlaybackWithoutStartingAudio() =
    runComposeUiTest {
      val player = FakeAnnotationAudioPlayer()
      val viewModel = createViewModel(player)
      setContent {
        MaterialTheme {
          AnnotationScreen(onBack = {}, viewModel = viewModel)
        }
      }

      waitUntil(timeoutMillis = 5_000L) { viewModel.uiState.value.spectrogram != null }
      onNodeWithText("Shakuhachi length").assertDoesNotExist()
      onNodeWithText("Playback speed").assertDoesNotExist()
      onNodeWithContentDescription("Playback settings").performClick()
      onNodeWithText("Shakuhachi length").assertExists()
      onNodeWithText("Source audio BPM").assertExists()
      onNodeWithText("Generated song BPM").assertExists()
      onNodeWithText("Playback tracks").assertExists()
      onNodeWithText("Playback speed").performScrollTo().performTouchInput { click() }
      onNodeWithText("0.5×").performClick()
      onNodeWithText("0.5×").assertExists()
      assertEquals(0.5f, player.speed)
      assertEquals(0, player.playCount)
    }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun importedAudioShowsPreparationProvenanceAndSwitchesSpectrogramSource() =
    runComposeUiTest {
      val storage =
        InMemoryAnnotationDraftStorage(
          listOf(importedDraft(durationMs = 1_000L, generated = emptyList(), reviewed = emptyList())),
        )
      val viewModel = createViewModel(FakeAnnotationAudioPlayer(), storage, SilentAudioFileReader())
      setContent {
        MaterialTheme {
          Box(Modifier.size(720.dp, 520.dp)) {
            AnnotationScreen(onBack = {}, viewModel = viewModel)
          }
        }
      }

      waitUntil(timeoutMillis = 5_000L) {
        val state = viewModel.uiState.value
        state.spectrogram != null && !state.isSpectrogramPreparing
      }
      val preparationReport = viewModel.uiState.value.audioPreparationReport
      assertEquals(AudioPreparationProfile.ANNOTATION_V1, preparationReport?.profile)
      assertEquals(16_000L, preparationReport?.sourceSampleCount)
      onNodeWithText("Preparation: annotation-v1", substring = true).assertExists()
      onNodeWithText("Filtering and channel selection affect analysis, not original-audio playback.")
        .assertExists()

      onNodeWithText("Original source").performClick()
      waitUntil(timeoutMillis = 5_000L) {
        val state = viewModel.uiState.value
        state.spectrogramSource == AnnotationSpectrogramSource.ORIGINAL && !state.isSpectrogramPreparing
      }
      onNodeWithText("Conditioned analysis").performClick()
      waitUntil(timeoutMillis = 5_000L) {
        val state = viewModel.uiState.value
        state.spectrogramSource == AnnotationSpectrogramSource.CONDITIONED && !state.isSpectrogramPreparing
      }
      assertEquals(1_000L, viewModel.uiState.value.durationMs)
      assertEquals(16_000L, storage.load("draft_resume")?.audioPreparationReport?.sourceSampleCount)

      viewModel.onScreenExited()
    }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun controlsStayAboveTheTimelineAndCollapseToGiveItMoreRoom() =
    runComposeUiTest {
      val player = FakeAnnotationAudioPlayer()
      val viewModel = createViewModel(player, audioFileReader = SilentAudioFileReader(72_000L))
      setContent {
        MaterialTheme {
          Box(Modifier.size(720.dp, 360.dp)) {
            AnnotationScreen(onBack = {}, viewModel = viewModel)
          }
        }
      }
      waitUntil(timeoutMillis = 5_000L) { viewModel.uiState.value.spectrogram != null }
      runOnIdle { player.completePreparation() }
      onNodeWithText("Ready ·", substring = true).assertDoesNotExist()

      val toggle = onNodeWithText("Hide controls")
      val timeline = onNodeWithContentDescription("Annotation timeline")
      val pinnedBounds = toggle.fetchSemanticsNode().boundsInRoot
      val expandedHeight = timeline.fetchSemanticsNode().boundsInRoot.height
      assertTrue(expandedHeight > 0f)

      timeline.performTouchInput { swipeLeft() }
      val scrolledTimeline = timeline.fetchSemanticsNode().config
      assertTrue(scrolledTimeline[SemanticsProperties.HorizontalScrollAxisRange].value() > 0f)
      assertFalse(SemanticsProperties.VerticalScrollAxisRange in scrolledTimeline)
      assertEquals(pinnedBounds, toggle.fetchSemanticsNode().boundsInRoot)
      val settings = onNodeWithContentDescription("Playback settings")
      val settingsBounds = settings.fetchSemanticsNode().boundsInRoot
      val saveBounds = onNodeWithText("Save / Load").fetchSemanticsNode().boundsInRoot
      assertEquals(saveBounds.center.y, settingsBounds.center.y, 1f)

      toggle.performClick()
      onNodeWithText("Add boundary").assertDoesNotExist()
      assertEquals(settingsBounds, settings.fetchSemanticsNode().boundsInRoot)
      onNodeWithContentDescription("Play").performClick()
      onNodeWithContentDescription("Pause").performClick()
      runOnIdle { viewModel.seekTo(12_000L) }
      onNodeWithContentDescription("Play").performClick()
      onNodeWithContentDescription("Stop").performClick()
      onNodeWithContentDescription("Play").assertExists()
      assertEquals(2, player.playCount)
      assertEquals(0L, viewModel.uiState.value.playbackPositionMs)
      onNodeWithText("Playback stopped.").assertDoesNotExist()
      assertTrue(timeline.fetchSemanticsNode().boundsInRoot.height > expandedHeight)
      timeline.performScrollToIndex(4)
      onNodeWithText("Show controls").performClick()

      assertEquals(pinnedBounds, toggle.fetchSemanticsNode().boundsInRoot)
      onNodeWithText("Add boundary").assertDoesNotExist()
      onNodeWithText("Split").assertExists()
    }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun hidingControlsExpandsTimelineAndKeepsNotesThatCrossTilesEditable() =
    runComposeUiTest {
      val rest = AnnotationDraftEvent(0L, 11_500L, null)
      val note = draftEvent().copy(startMs = 11_500L, endMs = 12_500L)
      val events = listOf(rest, note)
      val storage = InMemoryAnnotationDraftStorage(listOf(importedDraft(24_000L, events, events)))
      val viewModel = createViewModel(FakeAnnotationAudioPlayer(), storage, SilentAudioFileReader(24_000L))
      setContent {
        MaterialTheme {
          Box(Modifier.size(720.dp, 520.dp)) {
            AnnotationScreen(onBack = {}, viewModel = viewModel)
          }
        }
      }
      waitUntil(timeoutMillis = 5_000L) { viewModel.uiState.value.spectrogram != null }

      val timeline = onNodeWithContentDescription("Annotation timeline")
      val expandedHeight = timeline.fetchSemanticsNode().boundsInRoot.height
      onNodeWithText("Hide controls").performClick()
      val chartHeight = timeline.fetchSemanticsNode().boundsInRoot.height
      assertTrue(chartHeight > expandedHeight)
      onNodeWithText("overlap is green", substring = true).assertDoesNotExist()
      timeline.performScrollToIndex(1)
      timeline.performTouchInput { click(Offset(width * 0.02f, height * 0.25f)) }
      onNode(hasText("Edit") and hasAnyAncestor(isPopup())).performClick()
      assertEquals(1, viewModel.uiState.value.selectedEventIndex)
      onNodeWithText("Cancel").performClick()

      onNodeWithText("Show controls").performClick()
      onNodeWithText("Focus").performScrollTo().performClick()
      onNodeWithText("Full timeline").assertExists()
      timeline.performTouchInput { click(Offset(width * 0.45f, height * 0.25f)) }
      onNode(hasText("Shift start") and hasAnyAncestor(isPopup())).assertExists()
      assertEquals(1, viewModel.uiState.value.selectedEventIndex)
    }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun registerPickerMarksTheEventAsRestWithoutChangingItsBounds() =
    runComposeUiTest {
      val event = draftEvent()
      val storage = InMemoryAnnotationDraftStorage(listOf(importedDraft(1_000L, listOf(event), listOf(event))))
      val viewModel = createViewModel(FakeAnnotationAudioPlayer(), storage)
      setContent {
        MaterialTheme {
          AnnotationScreen(onBack = {}, viewModel = viewModel)
        }
      }
      waitUntil(timeoutMillis = 5_000L) {
        val notes = viewModel.uiState.value.notes
        notes.isNotEmpty()
      }

      onNodeWithText("Edit pitch").performScrollTo().performClick()
      onNodeWithText("Register").performTouchInput { click() }
      onNode(hasText("Rest") and hasAnyAncestor(isPopup())).performClick()
      onNodeWithText("Note").assertDoesNotExist()
      onNodeWithText("Apply").performClick()
      assertEquals(
        listOf(noteEvent(event).copy(note = null, reviewDecision = AnnotationReviewDecision.CORRECTED)),
        viewModel.uiState.value.notes,
      )

      onNodeWithText("Undo").performScrollTo().performClick()
      assertEquals(listOf(noteEvent(event)), viewModel.uiState.value.notes)
    }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun reviewQueueExplainsFlagsAndKeepsUnflaggedEventsNavigable() =
    runComposeUiTest {
      val baseNote = checkNotNull(draftEvent().note)
      val flaggedEvent =
        AnnotationDraftEvent(
          0L,
          1_000L,
          baseNote.copy(transcriptionConfidence = 0.2f),
        )
      val unflaggedEvent =
        AnnotationDraftEvent(
          1_000L,
          2_000L,
          baseNote.copy(transcriptionConfidence = 0.8f),
        )
      val events = listOf(flaggedEvent, unflaggedEvent)
      val storedDraft =
        importedDraft(2_000L, events, events).copy(
          pitchContour =
            listOf(
              PitchContourPoint(1_025.0, 440f, 0.8f),
              PitchContourPoint(1_050.0, 440f, 0.8f),
              PitchContourPoint(1_075.0, 440f, 0.8f),
            ),
        )
      val storage = InMemoryAnnotationDraftStorage(listOf(storedDraft))
      val viewModel = createViewModel(FakeAnnotationAudioPlayer(), storage, SilentAudioFileReader(2_000L))
      setContent { MaterialTheme { AnnotationScreen(onBack = {}, viewModel = viewModel) } }
      waitUntil(timeoutMillis = 15_000L) { viewModel.uiState.value.spectrogram != null }

      onNodeWithText("Review queue (1)").performScrollTo().performClick()
      onNodeWithText("Low detector support", substring = true).assertExists()
      onNodeWithText("support is not an accuracy probability", substring = true).assertExists()
      onNodeWithText("Confirm").performClick()
      onNodeWithText("No pending flagged spans. Review every event to inspect unflagged spans.").assertExists()
      onNodeWithText("Show every event").performClick()
      onNodeWithText("Event 2 · 1000–2000 ms · OTSU RO").assertExists()
      onAllNodesWithText("Open event")[1].performClick()
      assertEquals(1, viewModel.uiState.value.selectedEventIndex)
    }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun sharedSongSearchOpensOnlyTheChosenRecordingAndShowsPlaybackPreparation() =
    runComposeUiTest {
      val player = FakeAnnotationAudioPlayer()
      val viewModel = createViewModel(player, openInitialRecording = false)
      setContent {
        var song by remember { mutableStateOf<ShakuhachiSong?>(null) }
        val selected = song
        MaterialTheme {
          if (selected == null) {
            AnnotationSongSelectionScreen(onBack = {}, onSelectSong = { song = it }, onResumeDraft = {}, viewModel = viewModel)
          } else {
            AnnotationScreen(onBack = { song = null }, initialSong = selected, viewModel = viewModel)
          }
        }
      }
      onNodeWithText("Select a song to annotate").assertExists()
      assertNull(player.preparedAudioPath)
      onNodeWithText("Lament Of The Storm - GOT").assertExists()
      onNodeWithText("Search by title, artist, catalog, school, or century...").performTextInput("shadows")
      onNodeWithText("Lament Of The Storm - GOT").assertDoesNotExist()
      onNodeWithText("Shadows In The Fog - GOT").performClick()
      onNodeWithText("Select a song to annotate").assertDoesNotExist()
      assertEquals("annotation-audio://GOT-Shadows-In-The-Fog", player.preparedAudioPath)
      waitUntil(timeoutMillis = 15_000) { viewModel.uiState.value.spectrogram != null }
      onNodeWithText("Opening source audio for playback…").assertExists()
      runOnIdle { player.completePreparation() }
      onNodeWithText("Opening source audio for playback…").assertDoesNotExist()
      onNodeWithContentDescription("Back from audio annotation").performClick()
      onNodeWithText("Select a song to annotate").assertExists()
    }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun annotationPickerShowsOnlyThreeGotRecordings() =
    runComposeUiTest {
      val viewModel = createViewModel(FakeAnnotationAudioPlayer(), openInitialRecording = false)
      setContent {
        MaterialTheme {
          AnnotationSongSelectionScreen(onBack = {}, onSelectSong = {}, onResumeDraft = {}, viewModel = viewModel)
        }
      }

      onNodeWithText("Select a song to annotate").assertExists()
      onNodeWithText("Lament Of The Storm - GOT").assertExists()
      onNodeWithText("Shadows In The Fog - GOT").assertExists()
      onNodeWithText("The Sun's Warm Embrace - GOT").assertExists()
      onNodeWithText("San-ya (Taizan-ha)").assertDoesNotExist()
      onNodeWithText("Asuka Reibo (Taizan-ha)").assertDoesNotExist()
      onNodeWithText("Taki Ochi (Taizan-ha)").assertDoesNotExist()
      onNodeWithText("Review 04", substring = true).assertDoesNotExist()
    }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun annotationPickerCanResumeAnOlderReviewedDraftAfterANewerImport() =
    runComposeUiTest {
      val reviewedEdit =
        draftEvent().copy(
          startMs = 150L,
          endMs = 430L,
          reviewDecision = AnnotationReviewDecision.CORRECTED,
        )
      val olderDraft =
        importedDraft(
          durationMs = 1_000L,
          generated = listOf(draftEvent()),
          reviewed = listOf(reviewedEdit),
        ).copy(id = "draft_old", title = "Review 04", updatedAtEpochMs = -1L)
      val newerDraft =
        importedDraft(
          durationMs = 1_000L,
          generated = listOf(draftEvent()),
          reviewed = listOf(draftEvent()),
        ).copy(id = "draft_new", title = "Recent recording.wav", updatedAtEpochMs = 200L)
      val draftStorage = InMemoryAnnotationDraftStorage(listOf(olderDraft, newerDraft))
      val viewModel = createViewModel(FakeAnnotationAudioPlayer(), draftStorage, openInitialRecording = false)
      var resumedDraftId: String? = null

      try {
        setContent {
          MaterialTheme {
            AnnotationSongSelectionScreen(
              onBack = {},
              onSelectSong = {},
              onResumeDraft = { draftId ->
                resumedDraftId = draftId
                viewModel.openImportedDraft(draftId)
              },
              viewModel = viewModel,
            )
          }
        }

        onNodeWithText("Recent recording.wav", substring = true).assertExists()
        onNodeWithText("Review 04", substring = true).assertExists()
        onNodeWithText("Updated 1969-12-31 · 1 of 1 events reviewed", substring = true).assertExists()
        onNodeWithText("Review 04", substring = true).performClick()
        assertEquals("draft_old", resumedDraftId)
        awaitAnalysis(viewModel)

        val restoredState = viewModel.uiState.value
        assertEquals("draft_old", restoredState.selectedSong?.id)
        assertTrue(restoredState.isLocalAudioDraft)
        assertEquals(150L, restoredState.notes.single().startMs)
        assertEquals(430L, restoredState.notes.single().endMs)
        assertEquals(AnnotationReviewDecision.CORRECTED, restoredState.notes.single().reviewDecision)
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun reviewBackupRestoresSameAudioReimportAndProtectsDifferentAudioOfSameDuration() =
    runBlocking {
      val acousticEvidence =
        AcousticPitchEstimate(
          medianFrequencyHz = 293.66f,
          pitchTableAlternatives =
            listOf(
              PitchIdentityAlternative(
                note = ShakuhachiNote.RO,
                register = ShakuhachiRegister.KAN,
                referenceFrequencyHz = 293.66f,
                centsFromMedian = 1.2f,
              ),
            ),
        )
      val generatedNote =
        checkNotNull(draftEvent().note).copy(
          volume = 0.55f,
          volumeFadeCount = 1,
          expressionCurve = listOf(NoteExpressionPoint(positionInSixteenths = 0.25, vibrato = 0.2f)),
        )
      val reviewedNote =
        generatedNote.copy(
          volume = 0.8f,
          volumeFadeCount = 0,
          volumeCrescendoCount = 2,
          dynamicSwell = true,
        )
      val generatedEvent = AnnotationDraftEvent(120L, 400L, generatedNote, acousticEvidence)
      val reviewedEvent =
        AnnotationDraftEvent(
          140L,
          420L,
          reviewedNote,
          acousticEvidence,
          AnnotationReviewDecision.CORRECTED,
        )
      val sourceDraft =
        importedDraft(1_000L, listOf(generatedEvent), listOf(reviewedEvent)).copy(
          leadingSilenceMs = 80L,
          generatedSongBpm = 96,
          length = ShakuhachiLength.L_1_6,
          pitchContour = listOf(PitchContourPoint(120.0, 293.66f, 0.88f)),
          sourceAudioBpm = 92,
          sourceTempoConfidence = 0.72f,
          audioChannelSelection = AudioChannelSelection.RIGHT,
        )
      val sourceStorage = InMemoryAnnotationDraftStorage(listOf(sourceDraft))
      val sourceAudioFileReader = RecordingStereoAudioFileReader()
      val sourceViewModel =
        createViewModel(
          FakeAnnotationAudioPlayer(),
          sourceStorage,
          sourceAudioFileReader,
          openInitialRecording = false,
        )
      val backup =
        try {
          sourceViewModel.openImportedDraft(sourceDraft.id)
          awaitReviewReady(sourceViewModel)
          checkNotNull(sourceViewModel.exportReviewBackup())
        } finally {
          sourceViewModel.onScreenExited()
        }

      val reimportedDraft =
        sourceDraft.copy(
          id = "draft_reimported",
          title = "Same audio reimport.wav",
          generatedEvents = listOf(draftEvent()),
          reviewedEvents = listOf(draftEvent()),
          audioChannelSelection = AudioChannelSelection.MIX,
        )
      val reimportStorage = InMemoryAnnotationDraftStorage(listOf(reimportedDraft))
      val reimportAudioFileReader = RecordingStereoAudioFileReader()
      val reimportViewModel =
        createViewModel(
          FakeAnnotationAudioPlayer(),
          reimportStorage,
          reimportAudioFileReader,
          openInitialRecording = false,
        )
      try {
        reimportViewModel.openImportedDraft(reimportedDraft.id)
        awaitReviewReady(reimportViewModel)
        val timelineEvent =
          AnnotationNoteEvent(
            startMs = 100L,
            endMs = 350L,
            note =
              ShakuhachiNoteWithRegister(
                note = ShakuhachiNote.CHI,
                register = ShakuhachiRegister.OTSU,
                noteDuration = 2,
                measuredDurationMs = 250L,
              ),
          )
        val timelineText =
          AnnotationTextCodec.format(
            sourceDraft.id,
            ShakuhachiLength.L_1_8,
            1_000L,
            listOf(timelineEvent),
            "local-audio;sha256=${sourceDraft.sourceFingerprint};review=unverified",
          )

        assertNull(reimportViewModel.loadAnnotations(timelineText))
        assertEquals(listOf(timelineEvent), reimportViewModel.uiState.value.notes)
        assertNull(reimportViewModel.loadReviewBackup(backup))
        awaitSpectrogramReady(reimportViewModel)
        assertEquals(AudioChannelSelection.RIGHT, reimportViewModel.uiState.value.audioChannelSelection)
        assertEquals(AudioChannelSelection.RIGHT, reimportAudioFileReader.selections.last())
        assertTrue(reimportViewModel.flushDraft())
        val restoredDraft = checkNotNull(reimportStorage.load(reimportedDraft.id))
        assertEquals(sourceDraft.generatedEvents, restoredDraft.generatedEvents)
        assertEquals(sourceDraft.reviewedEvents, restoredDraft.reviewedEvents)
        assertEquals(sourceDraft.sourceFingerprint, restoredDraft.sourceFingerprint)
        assertEquals(sourceDraft.leadingSilenceMs, restoredDraft.leadingSilenceMs)
        assertEquals(sourceDraft.generatedSongBpm, restoredDraft.generatedSongBpm)
        assertEquals(sourceDraft.length, restoredDraft.length)
        assertEquals(sourceDraft.pitchContour, restoredDraft.pitchContour)
        assertEquals(sourceDraft.sourceAudioBpm, restoredDraft.sourceAudioBpm)
        assertEquals(sourceDraft.sourceTempoConfidence, restoredDraft.sourceTempoConfidence)
        assertEquals(AudioChannelSelection.RIGHT, restoredDraft.audioChannelSelection)
      } finally {
        reimportViewModel.onScreenExited()
      }

      val differentDraft =
        reimportedDraft.copy(
          id = sourceDraft.id,
          sourceFingerprint = "b".repeat(64),
        )
      val differentStorage = InMemoryAnnotationDraftStorage(listOf(differentDraft))
      val differentViewModel =
        createViewModel(
          FakeAnnotationAudioPlayer(),
          differentStorage,
          SilentAudioFileReader(1_000L),
          openInitialRecording = false,
        )
      try {
        differentViewModel.openImportedDraft(differentDraft.id)
        awaitReviewReady(differentViewModel)
        assertTrue(differentViewModel.flushDraft())
        val beforeRestore = checkNotNull(differentStorage.load(differentDraft.id))
        val notesBeforeRestore = differentViewModel.uiState.value.notes
        val mismatchedTimeline =
          AnnotationTextCodec.format(
            sourceDraft.id,
            ShakuhachiLength.L_1_8,
            1_000L,
            listOf(
              AnnotationNoteEvent(
                100L,
                350L,
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2),
              ),
            ),
            "local-audio;sha256=${sourceDraft.sourceFingerprint};review=unverified",
          )
        assertEquals(
          "These annotations are for a different recording.",
          differentViewModel.loadAnnotations(mismatchedTimeline),
        )

        val error = differentViewModel.loadReviewBackup(backup)

        assertEquals("This review backup belongs to a different audio file.", error)
        assertEquals(notesBeforeRestore, differentViewModel.uiState.value.notes)
        assertTrue(differentViewModel.flushDraft())
        assertEquals(beforeRestore, differentStorage.load(differentDraft.id))
      } finally {
        differentViewModel.onScreenExited()
      }
    }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun annotationTransferClearlySeparatesTimelineTextFromReviewBackup() =
    runComposeUiTest {
      val event = draftEvent()
      val storage = InMemoryAnnotationDraftStorage(listOf(importedDraft(1_000L, listOf(event), listOf(event))))
      val viewModel = createViewModel(FakeAnnotationAudioPlayer(), storage)
      try {
        setContent { MaterialTheme { AnnotationScreen(onBack = {}, viewModel = viewModel) } }
        waitUntil(timeoutMillis = 15_000L) {
          val state = viewModel.uiState.value
          state.spectrogram != null && state.analysisStage == null && !state.isTranscriptionPreparing
        }
        onNodeWithText("Save / Load").performClick()

        onNodeWithText("Timeline only").assertExists()
        onNodeWithText("Timeline-only text").assertExists()
        onNodeWithText("Does not include generated events", substring = true).assertExists()
        onNodeWithText("Timeline-only text").performTextInput("timeline input")
        onNodeWithText("Review backup").performClick()
        onNodeWithText("Review backup text").performTextInput("backup input")
        onNodeWithText("Timeline only").performClick()
        onNodeWithText("timeline input", substring = true).assertExists()
        onNodeWithText("Review backup").performClick()
        onNodeWithText("backup input", substring = true).assertExists()
        onNodeWithText("Full review backup", substring = true).assertExists()
        onNodeWithText("source fingerprint", substring = true).assertExists()
        onNodeWithText("Review backup text").assertExists()
        onNodeWithText("Restore backup").assertExists()
      } finally {
        viewModel.onScreenExited()
      }
    }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun playbackPickerOffersSeparateHumanAndGeneratedTracks() =
    runComposeUiTest {
      val viewModel = createViewModel(FakeAnnotationAudioPlayer())
      setContent { MaterialTheme { AnnotationScreen(onBack = {}, viewModel = viewModel) } }
      waitUntil(timeoutMillis = 15_000L) { viewModel.uiState.value.spectrogram != null }
      onNodeWithContentDescription("Playback settings").performClick()
      onNodeWithText("Playback tracks").performScrollTo().performTouchInput { click() }
      onNode(hasText("Audio only") and hasAnyAncestor(isPopup())).assertExists()
      onNode(hasText("Generated only") and hasAnyAncestor(isPopup())).assertExists()
      onNode(hasText("Audio + generated") and hasAnyAncestor(isPopup())).assertExists()
      onNode(hasText("Audio + human") and hasAnyAncestor(isPopup())).assertExists()
      onNode(hasText("Human notation only") and hasAnyAncestor(isPopup())).performClick()
      assertEquals(AnnotationPlaybackMode.HUMAN, viewModel.uiState.value.playbackMode)
    }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun playbackPickerHidesAndRejectsHumanTracksWithoutAReference() =
    runComposeUiTest {
      val event = draftEvent()
      val storage = InMemoryAnnotationDraftStorage(listOf(importedDraft(1_000L, listOf(event), listOf(event))))
      val viewModel = createViewModel(FakeAnnotationAudioPlayer(), storage)
      setContent { MaterialTheme { AnnotationScreen(onBack = {}, viewModel = viewModel) } }
      waitUntil(timeoutMillis = 5_000L) { viewModel.uiState.value.spectrogram != null }
      onNodeWithContentDescription("Playback settings").performClick()
      onNodeWithText("Playback tracks").performScrollTo().performTouchInput { click() }
      onNode(hasText("Audio only") and hasAnyAncestor(isPopup())).assertExists()
      onNode(hasText("Audio + generated") and hasAnyAncestor(isPopup())).assertExists()
      onNodeWithText("Human notation only").assertDoesNotExist()
      onNodeWithText("Audio + human").assertDoesNotExist()
      onNode(hasText("Generated only") and hasAnyAncestor(isPopup())).performClick()
      runOnIdle { viewModel.setPlaybackMode(AnnotationPlaybackMode.HUMAN) }
      assertEquals(AnnotationPlaybackMode.GENERATED, viewModel.uiState.value.playbackMode)
    }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun importedAudioLengthModeControlsAnalysisAndResolutionSurvivesResume() =
    runComposeUiTest {
      val draftStorage = InMemoryAnnotationDraftStorage()
      val resourceReader =
        object : MidiResourceReader {
          override fun getMidiFilesFromResources(): List<String> = emptyList()

          override fun readFileAsBytes(filePath: String): ByteArray =
            if (filePath == "bundled-songs.json" || filePath == "imported-notation-index.json") {
              "[]".encodeToByteArray()
            } else {
              ByteArray(0)
            }
        }
      val songDatabase = ShakuhachiSongDatabase(MidiShakuConverter(MidiParser(resourceReader)))
      val importViewModel =
        HeroViewModel(
          audioCapture = FakeAudioCapture(),
          expectedNoteDetector = GoertzelNoteDetector(),
          preferences = InMemoryAppPreferences(),
          songDatabase = songDatabase,
          savedSongStorage = InMemorySavedSongStorage(),
          songShareService = InMemorySongShareService(),
          tonePlayer = FakeTonePlayer(),
          playbackWaitScale = 0f,
          annotationDraftStorage = draftStorage,
        )
      val annotationViewModels = mutableListOf<AnnotationViewModel>()

      fun newAnnotationViewModel(): AnnotationViewModel =
        createViewModel(
          FakeAnnotationAudioPlayer(),
          draftStorage,
          SilentAudioFileReader(),
          openInitialRecording = false,
        ).also { viewModel -> annotationViewModels.add(viewModel) }

      fun closeAnnotationViewModel(viewModel: AnnotationViewModel) {
        viewModel.onScreenExited()
        annotationViewModels.remove(viewModel)
      }

      fun awaitImportedReview(viewModel: AnnotationViewModel) {
        waitUntil(timeoutMillis = 15_000L) {
          val state = viewModel.uiState.value
          state.spectrogram != null || (state.analysisStage == null && state.status != null)
        }
        val state = viewModel.uiState.value
        assertTrue(state.spectrogram != null, state.status ?: "Audio annotation did not produce a spectrogram.")
      }
      try {
        val preferredLength = ShakuhachiLength.L_1_6
        importViewModel.setLength(preferredLength)
        withTimeout(1_000) {
          while (importViewModel.uiState.value.selectedLength != preferredLength) delay(5)
        }
        importViewModel.setLengthSelectionMode(TranscriptionLengthMode.AUTOMATIC)
        importViewModel.importFile("automatic.wav", "automatic.wav")
        withTimeout(1_000) {
          while (importViewModel.uiState.value.annotationDraftId == null) delay(5)
        }
        val automaticDraftId = checkNotNull(importViewModel.uiState.value.annotationDraftId)
        val importedAutomaticDraft = checkNotNull(draftStorage.load(automaticDraftId))
        assertEquals(preferredLength, importedAutomaticDraft.preferredLength)
        assertEquals(TranscriptionLengthMode.AUTOMATIC, importedAutomaticDraft.lengthSelectionMode)
        assertNull(importedAutomaticDraft.resolvedLength)

        val automaticViewModel = newAnnotationViewModel()
        setContent { MaterialTheme { AnnotationScreen(onBack = {}, viewModel = automaticViewModel) } }
        automaticViewModel.openImportedDraft(automaticDraftId)
        awaitImportedReview(automaticViewModel)
        val automaticState = automaticViewModel.uiState.value
        assertEquals(TranscriptionLengthMode.AUTOMATIC, automaticState.lengthSelectionMode)
        assertEquals(preferredLength, automaticState.shakuhachiLength)
        assertTrue(automaticState.lengthIsAmbiguous)
        assertEquals(ShakuhachiLength.allLengths.toSet(), automaticState.lengthCandidates.toSet())

        val resolvedLength = ShakuhachiLength.L_2_4
        automaticViewModel.setShakuhachiLength(resolvedLength)
        waitUntil(timeoutMillis = 15_000L) {
          val state = automaticViewModel.uiState.value
          !state.isTranscriptionPreparing && state.pendingShakuhachiLength == null
        }
        assertTrue(automaticViewModel.flushDraft())
        val resolvedAutomaticDraft = checkNotNull(draftStorage.load(automaticDraftId))
        assertEquals(preferredLength, resolvedAutomaticDraft.preferredLength)
        assertEquals(TranscriptionLengthMode.AUTOMATIC, resolvedAutomaticDraft.lengthSelectionMode)
        assertEquals(resolvedLength, resolvedAutomaticDraft.resolvedLength)
        assertTrue(resolvedAutomaticDraft.lengthIsAmbiguous)
        assertEquals(automaticState.lengthCandidates.toSet(), resolvedAutomaticDraft.lengthCandidates.toSet())

        waitForIdle()
        val displayedCandidates =
          automaticViewModel.uiState.value.lengthCandidates
            .joinToString(", ") { length -> "${length.value} shaku" }
        val ambiguityNotice =
          "The analysis could not distinguish these flute lengths: $displayedCandidates. " +
            "Current selection: ${resolvedLength.value} shaku."
        onNodeWithText(ambiguityNotice).assertExists()
        closeAnnotationViewModel(automaticViewModel)

        val resumedViewModel = newAnnotationViewModel()
        resumedViewModel.openImportedDraft(automaticDraftId)
        awaitImportedReview(resumedViewModel)
        assertEquals(TranscriptionLengthMode.AUTOMATIC, resumedViewModel.uiState.value.lengthSelectionMode)
        assertEquals(resolvedLength, resumedViewModel.uiState.value.shakuhachiLength)
        assertTrue(resumedViewModel.uiState.value.lengthIsAmbiguous)
        assertEquals(
          automaticState.lengthCandidates.toSet(),
          resumedViewModel.uiState.value.lengthCandidates
            .toSet(),
        )
        closeAnnotationViewModel(resumedViewModel)

        val knownLength = ShakuhachiLength.L_2_4
        importViewModel.setLength(knownLength)
        withTimeout(1_000) {
          while (importViewModel.uiState.value.selectedLength != knownLength) delay(5)
        }
        importViewModel.setLengthSelectionMode(TranscriptionLengthMode.KNOWN_LENGTH)
        importViewModel.importFile("known.wav", "known.wav")
        withTimeout(1_000) {
          while (importViewModel.uiState.value.annotationDraftId == automaticDraftId) delay(5)
        }
        val knownDraftId = checkNotNull(importViewModel.uiState.value.annotationDraftId)
        val importedKnownDraft = checkNotNull(draftStorage.load(knownDraftId))
        assertEquals(knownLength, importedKnownDraft.preferredLength)
        assertEquals(TranscriptionLengthMode.KNOWN_LENGTH, importedKnownDraft.lengthSelectionMode)
        assertEquals(knownLength, importedKnownDraft.resolvedLength)

        val knownViewModel = newAnnotationViewModel()
        knownViewModel.openImportedDraft(knownDraftId)
        awaitImportedReview(knownViewModel)
        val knownState = knownViewModel.uiState.value
        assertEquals(TranscriptionLengthMode.KNOWN_LENGTH, knownState.lengthSelectionMode)
        assertEquals(knownLength, knownState.shakuhachiLength)
        assertEquals(listOf(knownLength), knownState.lengthCandidates)
        assertFalse(knownState.lengthIsAmbiguous)
      } finally {
        annotationViewModels.forEach { viewModel -> viewModel.onScreenExited() }
        importViewModel.cleanup()
      }
    }

  @Test
  fun importedStereoDraftCanChangeAnalysisChannelAndPersistIt() =
    runBlocking {
      val sourceDraft = importedDraft(durationMs = 0L, generated = emptyList(), reviewed = emptyList())
      val storage = InMemoryAnnotationDraftStorage(listOf(sourceDraft))
      val audioFileReader = RecordingStereoAudioFileReader()
      val viewModel =
        createViewModel(
          FakeAnnotationAudioPlayer(),
          storage,
          audioFileReader,
          openInitialRecording = false,
        )

      try {
        viewModel.openImportedDraft(sourceDraft.id)
        awaitReviewReady(viewModel)

        val initialState = viewModel.uiState.value
        assertEquals(2, initialState.audioChannelCount)
        assertEquals(AudioChannelSelection.MIX, initialState.audioChannelSelection)
        assertTrue(initialState.canChangeAudioChannel)

        viewModel.setAudioChannelSelection(AudioChannelSelection.LEFT)
        awaitReviewReady(viewModel)
        assertTrue(viewModel.flushDraft())

        val savedDraft = checkNotNull(storage.load(sourceDraft.id))
        assertEquals(AudioChannelSelection.LEFT, viewModel.uiState.value.audioChannelSelection)
        assertEquals(AudioChannelSelection.LEFT, savedDraft.audioChannelSelection)
        assertEquals(sourceDraft.audioPath, savedDraft.audioPath)
        assertTrue(audioFileReader.selections.contains(AudioChannelSelection.LEFT))
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun enteringDuringInitialDraftDecodeDoesNotStartAnotherRefresh() =
    runBlocking {
      val sourceDraft = importedDraft(durationMs = 0L, generated = emptyList(), reviewed = emptyList())
      val storage = InMemoryAnnotationDraftStorage(listOf(sourceDraft))
      val audioFileReader = RecordingStereoAudioFileReader()
      val viewModel =
        createViewModel(
          FakeAnnotationAudioPlayer(),
          storage,
          audioFileReader,
          openInitialRecording = false,
        )

      try {
        viewModel.openImportedDraft(sourceDraft.id)
        viewModel.onScreenEntered()
        awaitReviewReady(viewModel)

        assertEquals(listOf(AudioChannelSelection.MIX), audioFileReader.selections)
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun failedReviewBackupChannelRefreshCannotReusePreviousAudioForLengthChange() =
    runBlocking {
      val sourceDraft =
        importedDraft(durationMs = 1_000L, generated = emptyList(), reviewed = emptyList()).copy(
          audioChannelSelection = AudioChannelSelection.RIGHT,
        )
      val sourceStorage = InMemoryAnnotationDraftStorage(listOf(sourceDraft))
      val sourceViewModel =
        createViewModel(
          FakeAnnotationAudioPlayer(),
          sourceStorage,
          RecordingStereoAudioFileReader(),
          openInitialRecording = false,
        )
      val backup =
        try {
          sourceViewModel.openImportedDraft(sourceDraft.id)
          awaitReviewReady(sourceViewModel)
          checkNotNull(sourceViewModel.exportReviewBackup())
        } finally {
          sourceViewModel.onScreenExited()
        }

      val reimportedDraft =
        sourceDraft.copy(
          id = "draft_reimported",
          title = "Same audio reimport.wav",
          audioChannelSelection = AudioChannelSelection.MIX,
        )
      val storage = InMemoryAnnotationDraftStorage(listOf(reimportedDraft))
      val audioFileReader = RecordingStereoAudioFileReader(failingSelection = AudioChannelSelection.RIGHT)
      val viewModel =
        createViewModel(
          FakeAnnotationAudioPlayer(),
          storage,
          audioFileReader,
          openInitialRecording = false,
        )

      try {
        viewModel.openImportedDraft(reimportedDraft.id)
        awaitReviewReady(viewModel)
        val initialLength = viewModel.uiState.value.shakuhachiLength
        assertNull(viewModel.loadReviewBackup(backup))
        awaitSpectrogramReady(viewModel)

        assertEquals(AudioChannelSelection.RIGHT, viewModel.uiState.value.audioChannelSelection)
        assertNull(viewModel.uiState.value.spectrogram)
        assertNull(viewModel.uiState.value.audioPreparationReport)
        assertEquals(listOf(AudioChannelSelection.MIX, AudioChannelSelection.RIGHT), audioFileReader.selections)

        viewModel.setShakuhachiLength(ShakuhachiLength.L_1_6)

        assertEquals(initialLength, viewModel.uiState.value.shakuhachiLength)
        assertFalse(viewModel.uiState.value.isTranscriptionPreparing)
        assertTrue(
          viewModel.uiState.value.status
            .orEmpty()
            .contains("Reopen or reimport"),
        )
        assertTrue(viewModel.flushDraft())
        assertNull(checkNotNull(storage.load(reimportedDraft.id)).audioPreparationReport)
      } finally {
        viewModel.onScreenExited()
      }
    }

  @Test
  fun stereoChannelSelectionIsBlockedAfterReviewedEdits() =
    runBlocking {
      val generated = draftEvent()
      val corrected =
        generated.copy(
          note = generated.note?.copy(note = ShakuhachiNote.RE),
          reviewDecision = AnnotationReviewDecision.CORRECTED,
        )
      val sourceDraft = importedDraft(durationMs = 1_000L, generated = listOf(generated), reviewed = listOf(corrected))
      val storage = InMemoryAnnotationDraftStorage(listOf(sourceDraft))
      val audioFileReader = RecordingStereoAudioFileReader()
      val viewModel =
        createViewModel(
          FakeAnnotationAudioPlayer(),
          storage,
          audioFileReader,
          openInitialRecording = false,
        )

      try {
        viewModel.openImportedDraft(sourceDraft.id)
        awaitReviewReady(viewModel)
        assertFalse(viewModel.uiState.value.canChangeAudioChannel)

        viewModel.setAudioChannelSelection(AudioChannelSelection.LEFT)

        assertEquals(AudioChannelSelection.MIX, viewModel.uiState.value.audioChannelSelection)
        assertTrue(
          viewModel.uiState.value.status
            .orEmpty()
            .contains("Reimport"),
        )
        assertEquals(listOf(AudioChannelSelection.MIX), audioFileReader.selections)
      } finally {
        viewModel.onScreenExited()
      }
    }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun stereoDraftShowsMixLeftAndRightAnalysisControls() =
    runComposeUiTest {
      val sourceDraft = importedDraft(durationMs = 0L, generated = emptyList(), reviewed = emptyList())
      val storage = InMemoryAnnotationDraftStorage(listOf(sourceDraft))
      val viewModel =
        createViewModel(
          FakeAnnotationAudioPlayer(),
          storage,
          RecordingStereoAudioFileReader(),
          openInitialRecording = false,
        )

      try {
        viewModel.openImportedDraft(sourceDraft.id)
        setContent { MaterialTheme { AnnotationScreen(onBack = {}, viewModel = viewModel) } }
        waitUntil(timeoutMillis = 15_000L) {
          val state = viewModel.uiState.value
          state.spectrogram != null && state.analysisStage == null && !state.isTranscriptionPreparing
        }

        onNodeWithText("Mix").assertExists()
        onNodeWithText("Left").assertExists()
        onNodeWithText("Right").assertExists()
        onNodeWithText("Left").performClick()
        waitUntil(timeoutMillis = 15_000L) {
          val state = viewModel.uiState.value
          state.audioChannelSelection == AudioChannelSelection.LEFT &&
            state.spectrogram != null &&
            state.analysisStage == null
        }
        onNodeWithText("Current analysis channel: Left").assertExists()
      } finally {
        viewModel.onScreenExited()
      }
    }

  private fun createViewModel(
    audioPlayer: FakeAnnotationAudioPlayer,
    draftStorage: InMemoryAnnotationDraftStorage = InMemoryAnnotationDraftStorage(),
    audioFileReader: AudioFileReader = SilentAudioFileReader(),
    onTonePlayed: () -> Unit = {},
    onTone: (Float, Long) -> Unit = { _, _ -> onTonePlayed() },
    openInitialRecording: Boolean = true,
    onRepeatArticulation: (Boolean) -> Unit = {},
    tonePlayer: TonePlayer? = null,
  ): AnnotationViewModel {
    val resourceReader =
      object : MidiResourceReader {
        override fun getMidiFilesFromResources(): List<String> = emptyList()

        override fun readFileAsBytes(filePath: String): ByteArray =
          if (filePath == "bundled-songs.json" || filePath == "imported-notation-index.json") "[]".encodeToByteArray() else ByteArray(0)
      }
    val songDatabase = ShakuhachiSongDatabase(MidiShakuConverter(MidiParser(resourceReader)))
    return AnnotationViewModel(
      songDatabase,
      audioPlayer,
      audioFileReader,
      tonePlayer ?: NoOpTonePlayer(onTone, onRepeatArticulation),
      draftStorage,
    ).also { viewModel ->
      if (openInitialRecording) {
        val draft = draftStorage.loadLatest()
        if (draft == null) {
          val songs = viewModel.uiState.value.songs
          viewModel.selectSong(songs.first())
        } else {
          viewModel.openImportedDraft(draft.id)
        }
      }
    }
  }

  private fun draftEvent() =
    AnnotationDraftEvent(
      startMs = 120L,
      endMs = 400L,
      note = ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 4, measuredDurationMs = 280L),
    )

  private fun importedDraft(
    durationMs: Long,
    generated: List<AnnotationDraftEvent>,
    reviewed: List<AnnotationDraftEvent>,
  ) = AudioAnnotationDraft(
    id = "draft_resume",
    title = "Local recording.wav",
    audioPath = "/private/audio.wav",
    sourceFingerprint = "a".repeat(64),
    durationMs = durationMs,
    leadingSilenceMs = 120L,
    generatedSongBpm = 80,
    length = ShakuhachiLength.L_1_8,
    generatedEvents = generated,
    reviewedEvents = reviewed,
    pitchContour = emptyList(),
    updatedAtEpochMs = 1L,
    sourceAudioBpm = 180,
    sourceTempoConfidence = 0.21f,
  )

  private fun noteEvent(event: AnnotationDraftEvent) =
    AnnotationNoteEvent(event.startMs, event.endMs, event.note, event.acousticPitchEstimate)

  private suspend fun awaitAnalysis(viewModel: AnnotationViewModel) {
    withTimeout(15_000) {
      while (viewModel.uiState.value.spectrogram == null) {
        delay(10)
      }
    }
  }

  private suspend fun awaitReviewReady(viewModel: AnnotationViewModel) {
    awaitAnalysis(viewModel)
    withTimeout(15_000) {
      while (viewModel.uiState.value.analysisStage != null || viewModel.uiState.value.isTranscriptionPreparing) {
        delay(10)
      }
    }
  }

  private suspend fun awaitSpectrogramReady(viewModel: AnnotationViewModel) {
    withTimeout(15_000) {
      while (viewModel.uiState.value.isSpectrogramPreparing) {
        delay(10)
      }
    }
  }
}

private class FakeAnnotationAudioPlayer : AnnotationAudioPlayer {
  private var onPrepared: ((Long) -> Unit)? = null
  var playCount = 0
    private set
  var preparedAudioPath: String? = null
    private set
  var seekPositionMs = 0L
    private set
  var speed = 1f
    private set

  override fun prepare(
    audioPath: String,
    onPrepared: (durationMs: Long) -> Unit,
    onCompleted: () -> Unit,
    onFailure: (String) -> Unit,
  ) {
    this.preparedAudioPath = audioPath
    this.onPrepared = onPrepared
  }

  fun completePreparation() {
    checkNotNull(onPrepared) { "Player preparation was not requested" }(1_000L)
  }

  override fun play() {
    playCount++
  }

  override fun pause() = Unit

  override fun setPlaybackSpeed(speed: Float) {
    this.speed = speed
  }

  override fun seekTo(positionMs: Long) {
    seekPositionMs = positionMs
  }

  override fun currentPositionMs(): Long = seekPositionMs

  override fun stop() = Unit
}

private class InMemoryAnnotationDraftStorage(
  initialDrafts: List<AudioAnnotationDraft> = emptyList(),
) : AnnotationDraftStorage {
  private val drafts = mutableMapOf<String, AudioAnnotationDraft>()

  init {
    initialDrafts.forEach(::save)
  }

  override fun copyRecording(
    sourcePath: String,
    displayName: String,
  ): AnnotationDraftSource {
    val id = "draft_import_${++nextSourceId}"
    return AnnotationDraftSource(
      id = id,
      title = displayName,
      audioPath = "/private/$id.wav",
      sourceFingerprint = "a".repeat(64),
      sourceAudioPath = sourcePath,
    )
  }

  override fun load(id: String): AudioAnnotationDraft? = drafts[id]

  override fun loadAll(): List<AudioAnnotationDraft> = drafts.values.sortedByDescending { draft -> draft.updatedAtEpochMs }

  override fun loadLatest(): AudioAnnotationDraft? = drafts.values.maxByOrNull { draft -> draft.updatedAtEpochMs }

  override fun save(draft: AudioAnnotationDraft) {
    drafts[draft.id] = draft
  }

  private var nextSourceId = 0
}

private class SilentAudioFileReader(
  private val durationMs: Long = 1_000L,
) : AudioFileReader {
  override fun streamAudioFile(
    path: String,
    onInfo: (AudioStreamInfo) -> Unit,
    onSamples: (FloatArray) -> Unit,
    channelSelection: AudioChannelSelection,
  ) {
    onInfo(AudioStreamInfo(sampleRate = 16_000, channels = 1, durationMs = durationMs))
    onSamples(FloatArray(16_000))
  }
}

private class RecordingStereoAudioFileReader(
  private val durationMs: Long = 1_000L,
  private val failingSelection: AudioChannelSelection? = null,
) : AudioFileReader {
  val selections = mutableListOf<AudioChannelSelection>()

  override fun streamAudioFile(
    path: String,
    onInfo: (AudioStreamInfo) -> Unit,
    onSamples: (FloatArray) -> Unit,
    channelSelection: AudioChannelSelection,
  ) {
    selections.add(channelSelection)
    if (channelSelection == failingSelection) error("Selected analysis channel is unavailable.")
    val sampleRate = 16_000
    val sampleCount = (sampleRate * durationMs / 1_000L).toInt()
    onInfo(AudioStreamInfo(sampleRate, channels = 2, durationMs = durationMs, frameCount = sampleCount.toLong()))
    onSamples(FloatArray(sampleCount))
  }
}

private class NoOpTonePlayer(
  private val onTonePlayed: (Float, Long) -> Unit = { _, _ -> },
  private val onRepeatArticulation: (Boolean) -> Unit = {},
) : TonePlayer {
  override fun playTone(
    frequency: Float,
    durationMs: Long,
    volume: Float,
    attackStrength: Float,
    releaseStrength: Float,
    vibrato: Float,
    tremoloAmplitude: Float,
    pitchBend: Float,
    decay: Float,
    expression: Float,
    brightness: Float,
    aftertouch: Float,
    portamento: Boolean,
    repeatArticulation: Boolean,
    endVolume: Float,
  ) {
    onTonePlayed(frequency, durationMs)
    onRepeatArticulation(repeatArticulation)
  }

  override fun stopTone() = Unit
}

private class BoundedSampleClockTonePlayer(
  private val queueCapacity: Int,
  private val prepareResult: Result<Unit> = Result.success(Unit),
  private val prepareGate: CompletableDeferred<Result<Unit>>? = null,
) : SampleClockTonePlayer {
  private var samplePosition = 0L
  private var generation = 0L
  private val pendingEvents = mutableListOf<TonePlaybackEvent>()
  val scheduledEvents = mutableListOf<TonePlaybackEvent>()

  override val sampleRateHz: Int = 1_000

  override suspend fun prepare(): Result<Unit> = prepareGate?.await() ?: prepareResult

  override fun currentSamplePosition(): Long = samplePosition

  override fun beginScheduledPlayback(): Long {
    generation++
    pendingEvents.clear()
    return generation
  }

  override fun schedule(event: TonePlaybackEvent): Boolean {
    if (event.generation != generation) return true
    if (pendingEvents.size >= queueCapacity) return false
    pendingEvents.add(event)
    scheduledEvents.add(event)
    return true
  }

  fun advanceTo(position: Long) {
    samplePosition = position
    while (pendingEvents.isNotEmpty() && pendingEvents.first().samplePosition <= position) {
      pendingEvents.removeAt(0)
    }
  }

  override fun playTone(
    frequency: Float,
    durationMs: Long,
    volume: Float,
    attackStrength: Float,
    releaseStrength: Float,
    vibrato: Float,
    tremoloAmplitude: Float,
    pitchBend: Float,
    decay: Float,
    expression: Float,
    brightness: Float,
    aftertouch: Float,
    portamento: Boolean,
    repeatArticulation: Boolean,
    endVolume: Float,
  ) = Unit

  override fun stopTone() {
    generation++
    pendingEvents.clear()
  }
}
