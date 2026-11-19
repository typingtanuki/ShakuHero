package com.shaku.hero.viewmodel

import com.shaku.hero.audio.AnnotationAudioPlayer
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.data.AnnotationDraftEvent
import com.shaku.hero.data.AnnotationDraftSource
import com.shaku.hero.data.AnnotationDraftStorage
import com.shaku.hero.data.AudioAnnotationDraft
import com.shaku.hero.data.AudioFileReader
import com.shaku.hero.data.AudioStreamInfo
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiResourceReader
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSongDatabase
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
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
        player.completePreparation()
        val state = viewModel.uiState.value
        assertEquals(1_500L, state.humanReferenceEvents.first().startMs)
        assertTrue(state.humanReferenceEvents.any { event -> event.startMs == 61_100L && event.note != null })

        assertEquals(AnnotationPlaybackMode.BOTH, state.playbackMode)
        viewModel.seekTo(1_500L)
        viewModel.startPlayback()
        assertEquals(1, player.playCount)
        assertEquals(1, tonePlayCount)

        viewModel.pausePlayback()
        viewModel.seekTo(61_100L)
        viewModel.startPlayback()

        assertEquals(2, player.playCount)
        assertTrue(tonePlayCount >= 2)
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

  private fun createViewModel(
    audioPlayer: FakeAnnotationAudioPlayer,
    draftStorage: InMemoryAnnotationDraftStorage = InMemoryAnnotationDraftStorage(),
    audioFileReader: AudioFileReader = SilentAudioFileReader(),
    onTonePlayed: () -> Unit = {},
  ): AnnotationViewModel {
    val resourceReader =
      object : MidiResourceReader {
        override fun getMidiFilesFromResources(): List<String> = emptyList()

        override fun readFileAsBytes(filePath: String): ByteArray =
          if (filePath == "bundled-songs.json" || filePath == "imported-notation-index.json") "[]".encodeToByteArray() else ByteArray(0)
      }
    val songDatabase = ShakuhachiSongDatabase(MidiShakuConverter(MidiParser(resourceReader)))
    return AnnotationViewModel(songDatabase, audioPlayer, audioFileReader, NoOpTonePlayer(onTonePlayed), draftStorage)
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
  private val onTonePlayed: () -> Unit = {},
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
  ) = onTonePlayed()

  override fun stopTone() = Unit
}
