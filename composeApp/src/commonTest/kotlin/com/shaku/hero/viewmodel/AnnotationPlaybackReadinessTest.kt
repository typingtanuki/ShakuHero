package com.shaku.hero.viewmodel

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.shaku.hero.audio.AnnotationAudioPlayer
import com.shaku.hero.audio.PitchContourPoint
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.data.AnnotationDraftEvent
import com.shaku.hero.data.AnnotationDraftSource
import com.shaku.hero.data.AnnotationDraftStorage
import com.shaku.hero.data.AnnotationReviewDecision
import com.shaku.hero.data.AudioAnnotationDraft
import com.shaku.hero.data.AudioFileReader
import com.shaku.hero.data.AudioStreamInfo
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiResourceReader
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.ShakuhachiSongDatabase
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import com.shaku.hero.ui.screens.AnnotationScreen
import com.shaku.hero.ui.screens.AnnotationSongSelectionScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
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
  fun selectingReviewSampleUsesItsBundledClipAndResumesSavedCorrections() =
    runBlocking {
      val player = FakeAnnotationAudioPlayer()
      val sample = annotationReviewSamples.first()
      val originalNote =
        ShakuhachiNoteWithRegister(
          ShakuhachiNote.RO,
          ShakuhachiRegister.OTSU,
          4,
          measuredDurationMs = 1_000L,
        )
      val savedEvent = AnnotationDraftEvent(0L, 1_000L, originalNote)
      val initialDraft =
        sample.newDraft().copy(
          durationMs = 1_000L,
          generatedEvents = listOf(savedEvent),
          reviewedEvents = listOf(savedEvent),
          updatedAtEpochMs = 1L,
        )
      val storage = InMemoryAnnotationDraftStorage(listOf(initialDraft))
      val viewModel = createViewModel(player, storage, openInitialRecording = false)

      try {
        viewModel.selectSong(sample.song)
        assertEquals("annotation-audio://${sample.recordingName}", player.preparedAudioPath)
        assertTrue(viewModel.uiState.value.isLocalAudioDraft)
        awaitAnalysis(viewModel)
        assertTrue(viewModel.setReviewDecision(0, AnnotationReviewDecision.DEFERRED))
        assertTrue(viewModel.flushDraft())
        assertEquals(
          AnnotationReviewDecision.DEFERRED,
          storage
            .load(sample.id)
            ?.reviewedEvents
            ?.single()
            ?.reviewDecision,
        )

        val correctedNote = ShakuhachiNote.RI
        viewModel.changeNote(0, correctedNote, originalNote.register)
        assertTrue(viewModel.flushDraft())

        val savedDraft = checkNotNull(storage.load(sample.id))
        assertEquals(sample.clipSha256, savedDraft.sourceFingerprint)
        assertEquals(viewModel.uiState.value.durationMs, savedDraft.durationMs)
        val savedEvent = savedDraft.reviewedEvents.single()
        val savedReviewNote = savedEvent.note?.note
        assertEquals(correctedNote, savedReviewNote)
        assertEquals(AnnotationReviewDecision.CORRECTED, savedEvent.reviewDecision)

        viewModel.onScreenExited()
        val resumedViewModel =
          createViewModel(
            FakeAnnotationAudioPlayer(),
            storage,
            openInitialRecording = false,
          )
        try {
          resumedViewModel.openImportedDraft(sample.id)
          awaitAnalysis(resumedViewModel)
          val resumedState = resumedViewModel.uiState.value
          val resumedEvent = resumedState.notes.single()
          val resumedNote = resumedEvent.note?.note
          assertEquals(correctedNote, resumedNote)
          assertEquals(AnnotationReviewDecision.CORRECTED, resumedEvent.reviewDecision)
        } finally {
          resumedViewModel.onScreenExited()
        }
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
      val event = draftEvent()
      val storage =
        InMemoryAnnotationDraftStorage(
          listOf(importedDraft(durationMs = 1_000L, generated = emptyList(), reviewed = listOf(event))),
        )
      val viewModel = createViewModel(player, storage)

      try {
        awaitAnalysis(viewModel)

        assertTrue(viewModel.uiState.value.isLocalAudioDraft)
        assertFalse(viewModel.uiState.value.hasDraftDurationMismatch)
        assertEquals("/private/audio.wav", player.preparedAudioPath)
        assertEquals(listOf(noteEvent(event)), viewModel.uiState.value.notes)

        viewModel.changeNote(0, ShakuhachiNote.CHI, ShakuhachiRegister.OTSU)
        withTimeout(1_000) {
          while (
            storage
              .load("draft_resume")
              ?.reviewedEvents
              ?.single()
              ?.note
              ?.note != ShakuhachiNote.CHI
          ) {
            delay(5)
          }
        }

        assertEquals(emptyList(), storage.load("draft_resume")?.generatedEvents)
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
        assertEquals(70L, player.seekPositionMs)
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
  fun changingBothTrackSpeedReplaysTheRemainingToneAtTheCurrentSourcePosition() =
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
        assertEquals(originalTone.first / 2f to 400L, tones.last())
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
  fun timelineDoublesHeightAndFocusKeepsNotesThatCrossTilesEditable() =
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

      onNodeWithText("Hide controls").performClick()
      val timeline = onNodeWithContentDescription("Annotation timeline")
      val chartHeight = timeline.fetchSemanticsNode().boundsInRoot.height
      assertEquals(320.dp, with(density) { chartHeight.toDp() })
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
  fun reviewSampleCanBeSelectedAndItsDraftAutosavesThroughThePicker() =
    runComposeUiTest {
      val player = FakeAnnotationAudioPlayer()
      val storage = InMemoryAnnotationDraftStorage()
      val viewModel = createViewModel(player, storage, openInitialRecording = false)
      val sample = annotationReviewSamples.first()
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

      onNodeWithText("Search by title, artist, catalog, school, or century...").performTextInput("Review 04")
      onNodeWithText(sample.song.title, substring = true).performClick()
      waitUntil(timeoutMillis = 15_000) {
        val selectedSong = viewModel.uiState.value.selectedSong
        selectedSong?.id == sample.id
      }
      assertEquals("annotation-audio://${sample.recordingName}", player.preparedAudioPath)
      waitUntil(timeoutMillis = 15_000) { viewModel.uiState.value.spectrogram != null }
      assertTrue(viewModel.uiState.value.isLocalAudioDraft)
      waitUntil(timeoutMillis = 5_000) { storage.load(sample.id) != null }
      assertEquals(sample.id, storage.load(sample.id)?.id)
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

  private fun createViewModel(
    audioPlayer: FakeAnnotationAudioPlayer,
    draftStorage: InMemoryAnnotationDraftStorage = InMemoryAnnotationDraftStorage(),
    audioFileReader: AudioFileReader = SilentAudioFileReader(),
    onTonePlayed: () -> Unit = {},
    onTone: (Float, Long) -> Unit = { _, _ -> onTonePlayed() },
    openInitialRecording: Boolean = true,
  ): AnnotationViewModel {
    val resourceReader =
      object : MidiResourceReader {
        override fun getMidiFilesFromResources(): List<String> = emptyList()

        override fun readFileAsBytes(filePath: String): ByteArray =
          if (filePath == "bundled-songs.json" || filePath == "imported-notation-index.json") "[]".encodeToByteArray() else ByteArray(0)
      }
    val songDatabase = ShakuhachiSongDatabase(MidiShakuConverter(MidiParser(resourceReader)))
    return AnnotationViewModel(songDatabase, audioPlayer, audioFileReader, NoOpTonePlayer(onTone), draftStorage).also { viewModel ->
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
  ): AnnotationDraftSource = error("No source copying needed in this test.")

  override fun load(id: String): AudioAnnotationDraft? = drafts[id]

  override fun loadLatest(): AudioAnnotationDraft? = drafts.values.maxByOrNull { draft -> draft.updatedAtEpochMs }

  override fun save(draft: AudioAnnotationDraft) {
    drafts[draft.id] = draft
  }
}

private class SilentAudioFileReader(
  private val durationMs: Long = 1_000L,
) : AudioFileReader {
  override fun streamAudioFile(
    path: String,
    onInfo: (AudioStreamInfo) -> Unit,
    onSamples: (FloatArray) -> Unit,
  ) {
    onInfo(AudioStreamInfo(sampleRate = 16_000, channels = 1, durationMs = durationMs))
    onSamples(FloatArray(16_000))
  }
}

private class NoOpTonePlayer(
  private val onTonePlayed: (Float, Long) -> Unit = { _, _ -> },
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
  ) = onTonePlayed(frequency, durationMs)

  override fun stopTone() = Unit
}
