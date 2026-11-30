package com.shaku.hero.viewmodel

import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.ExpectedNoteDetector
import com.shaku.hero.audio.GoertzelNoteDetector
import com.shaku.hero.audio.SongToneStyle
import com.shaku.hero.audio.TONE_OUTPUT_FAILURE_TITLE
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.data.AnnotationDraftSource
import com.shaku.hero.data.AnnotationDraftStorage
import com.shaku.hero.data.AudioAnnotationDraft
import com.shaku.hero.data.AudioChannelSelection
import com.shaku.hero.data.AudioFileReader
import com.shaku.hero.data.AudioStreamInfo
import com.shaku.hero.data.InMemoryAppPreferences
import com.shaku.hero.data.InMemorySavedSongStorage
import com.shaku.hero.data.InMemorySongShareService
import com.shaku.hero.data.KinkoNoteTiming
import com.shaku.hero.data.KinkoScoreTiming
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiResourceReader
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.PerformanceTake
import com.shaku.hero.data.PerformanceTakeStorage
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.ShakuhachiSongDatabase
import com.shaku.hero.data.notation.CardSize
import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.notation.RegisterGlyphSet
import com.shaku.hero.data.notation.TimingNotation
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.TimeMark
import kotlin.time.TimeSource

class FakeAudioCapture : AudioCapture {
  var releaseCount = 0
  var startCount = 0
  var permissionGranted = true
  var permissionGate: CompletableDeferred<Unit>? = null
  private var sampleObserver: ((AudioCapture.AudioSample) -> Unit)? = null
  override val captureState = MutableStateFlow(AudioCapture.CaptureState.IDLE)
  override val audioSamples = MutableStateFlow(AudioCapture.AudioSample(FloatArray(0), 44100, 0L))

  override fun setAudioSampleObserver(observer: ((AudioCapture.AudioSample) -> Unit)?) {
    sampleObserver = observer
  }

  fun emitSample(sample: AudioCapture.AudioSample) {
    sampleObserver?.invoke(sample)
  }

  override suspend fun startCapture(
    sampleRate: Int,
    bufferSize: Int,
  ): Boolean {
    startCount++
    captureState.value = AudioCapture.CaptureState.CAPTURING
    return true
  }

  override suspend fun stopCapture() {
    captureState.value = AudioCapture.CaptureState.IDLE
  }

  override suspend fun hasMicrophonePermission(): Boolean {
    permissionGate?.await()
    return permissionGranted
  }

  override suspend fun requestMicrophonePermission() = true

  override fun release() {
    releaseCount++
  }
}

private class WrongExpectedNoteDetector : ExpectedNoteDetector {
  override fun detectExpectedNote(
    samples: FloatArray,
    sampleRate: Int,
    expectedFrequency: Float,
    precision: Float,
    expectedFrequencyRange: ClosedFloatingPointRange<Float>?,
  ) = ExpectedNoteDetector.DetectionResult(false, 1f, expectedFrequency * 1.5f, 0f, 0L)

  override fun reset() = Unit
}

private class PieceLearningNearMissDetector : ExpectedNoteDetector {
  override fun detectExpectedNote(
    samples: FloatArray,
    sampleRate: Int,
    expectedFrequency: Float,
    precision: Float,
    expectedFrequencyRange: ClosedFloatingPointRange<Float>?,
  ): ExpectedNoteDetector.DetectionResult {
    val isNearMiss = samples.firstOrNull() == 0.2f
    return ExpectedNoteDetector.DetectionResult(
      isExpected = !isNearMiss,
      confidence = 1f,
      detectedFrequency = if (isNearMiss) expectedFrequency * 0.9438743f else expectedFrequency,
      proximity = 1f,
      timestamp = 0L,
    )
  }

  override fun reset() = Unit
}

class FakeTonePlayer : TonePlayer {
  var stopCount = 0
  var outputLatencyMs = 0L
  var prepareResult: Result<Unit> = Result.success(Unit)
  var startedTake: PerformanceTake? = null
  var lastTakeMix = 0f
  var takePauseCount = 0
  var takeResumeCount = 0
  val playCallTimes = mutableListOf<TimeMark>()
  val playDurations = mutableListOf<Long>()

  override suspend fun prepare(): Result<Unit> = prepareResult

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
    playCallTimes.add(TimeSource.Monotonic.markNow())
    playDurations.add(durationMs)
  }

  override fun stopTone() {
    stopCount++
  }

  override fun startTakePlayback(
    take: PerformanceTake,
    takeMix: Float,
  ) {
    startedTake = take
    lastTakeMix = takeMix
  }

  override fun setTakeMix(takeMix: Float) {
    lastTakeMix = takeMix
  }

  override fun pauseTakePlayback() {
    takePauseCount++
  }

  override fun resumeTakePlayback() {
    takeResumeCount++
  }

  override fun getLatencyMs(): Long = outputLatencyMs
}

class FakeAudioFileReader : AudioFileReader {
  override fun streamAudioFile(
    path: String,
    onInfo: (AudioStreamInfo) -> Unit,
    onSamples: (FloatArray) -> Unit,
    channelSelection: AudioChannelSelection,
  ) {
    onInfo(AudioStreamInfo(sampleRate = 44100, channels = 1, durationMs = 1L))
    onSamples(floatArrayOf(0f, 0.25f, -0.25f, 0f))
  }
}

private class FakePerformanceTakeStorage : PerformanceTakeStorage {
  var take: PerformanceTake? = null
  var failSave = false

  override fun load(songId: String): PerformanceTake? = take?.takeIf { it.songId == songId }

  override fun save(take: PerformanceTake) {
    if (failSave) error("storage unavailable")
    this.take = take
  }

  override fun delete(songId: String) {
    if (take?.songId == songId) take = null
  }
}

class HeroViewModelTest {
  private lateinit var viewModel: HeroViewModel
  private lateinit var audioCapture: FakeAudioCapture
  private lateinit var tonePlayer: FakeTonePlayer

  @BeforeTest
  fun setup() {
    audioCapture = FakeAudioCapture()
    tonePlayer = FakeTonePlayer()
    viewModel = createViewModel(audioCapture, tonePlayer, 1f)
  }

  private fun createViewModel(
    audioCapture: FakeAudioCapture,
    tonePlayer: FakeTonePlayer,
    playbackWaitScale: Float,
    expectedNoteDetector: ExpectedNoteDetector = GoertzelNoteDetector(),
    recoveryWaitScale: Float = 1f,
    performanceTakeStorage: PerformanceTakeStorage? = null,
    annotationDraftStorage: AnnotationDraftStorage? = null,
  ): HeroViewModel {
    val reader =
      object : MidiResourceReader {
        override fun getMidiFilesFromResources(): List<String> = emptyList()

        override fun readFileAsBytes(filePath: String): ByteArray =
          if (filePath == "bundled-songs.json" || filePath == "imported-notation-index.json") "[]".encodeToByteArray() else ByteArray(0)
      }
    val songDatabase = ShakuhachiSongDatabase(MidiShakuConverter(MidiParser(reader)))
    return HeroViewModel(
      audioCapture,
      expectedNoteDetector,
      InMemoryAppPreferences(),
      songDatabase,
      savedSongStorage = InMemorySavedSongStorage(),
      songShareService = InMemorySongShareService(),
      tonePlayer = tonePlayer,
      playbackWaitScale = playbackWaitScale,
      recoveryWaitScale = recoveryWaitScale,
      expectedNoteDetectorFactory = { expectedNoteDetector },
      performanceTakeStorage = performanceTakeStorage,
      annotationDraftStorage = annotationDraftStorage,
    )
  }

  @Test
  fun takesToolbarStartsHiddenAndCanBeToggled() {
    assertFalse(viewModel.uiState.value.showPerformanceTakeControls)

    viewModel.togglePerformanceTakeControls()

    assertTrue(viewModel.uiState.value.showPerformanceTakeControls)
    viewModel.togglePerformanceTakeControls()
    assertFalse(viewModel.uiState.value.showPerformanceTakeControls)
  }

  @Test
  fun takesToolbarCannotBeHiddenWhileMicrophoneStartupIsPending() =
    runBlocking {
      val capture = FakeAudioCapture()
      capture.permissionGate = CompletableDeferred()
      val takeViewModel =
        createViewModel(
          capture,
          FakeTonePlayer(),
          1f,
          performanceTakeStorage = FakePerformanceTakeStorage(),
        )
      val song =
        ShakuhachiSong(
          id = "pending-take",
          title = "Pending take",
          notes =
            listOf(
              ShakuhachiNoteWithRegister(
                note = ShakuhachiNote.RO,
                register = ShakuhachiRegister.OTSU,
                noteDuration = 4,
              ),
            ),
        )
      takeViewModel.selectSong(song)
      withTimeout(1000) {
        while (
          takeViewModel.uiState.value.selectedSong
            ?.id != song.id
        ) {
          delay(5)
        }
      }
      takeViewModel.togglePerformanceTakeControls()
      takeViewModel.startPerformanceTake()
      takeViewModel.togglePerformanceTakeControls()

      assertTrue(takeViewModel.uiState.value.showPerformanceTakeControls)

      capture.permissionGate?.complete(Unit)
      withTimeout(1000) {
        while (!takeViewModel.uiState.value.isRecordingTake) delay(5)
      }
      takeViewModel.cleanup()
    }

  @Test
  fun aSlowPreviousSongSelectionCannotOverwriteANewerSelection() =
    runBlocking {
      val loadStarted = CompletableDeferred<Unit>()
      val storage =
        object : PerformanceTakeStorage {
          override fun load(songId: String): PerformanceTake? {
            if (songId == "slow-song") {
              runBlocking {
                loadStarted.complete(Unit)
                delay(200)
              }
            }
            return PerformanceTake(songId, 1000, 0, 0f, ShortArray(if (songId == "slow-song") 900 else 300))
          }

          override fun save(take: PerformanceTake) = Unit

          override fun delete(songId: String) = Unit
        }
      val selectionViewModel = createViewModel(FakeAudioCapture(), FakeTonePlayer(), 1f, performanceTakeStorage = storage)
      val slowSong =
        ShakuhachiSong(
          id = "slow-song",
          title = "Slow",
          notes = listOf(ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 1)),
        )
      val newerSong = slowSong.copy(id = "newer-song", title = "Newer")

      selectionViewModel.selectSong(slowSong)
      withTimeout(1000) { loadStarted.await() }
      selectionViewModel.selectSong(newerSong)
      withTimeout(1000) {
        while (selectionViewModel.uiState.value.selectedSong != newerSong) delay(5)
      }
      delay(250)

      assertEquals(newerSong, selectionViewModel.uiState.value.selectedSong)
      assertEquals(300L, selectionViewModel.uiState.value.performanceTakeDurationMs)
      selectionViewModel.cleanup()
    }

  @Test
  fun fakeAudioFileReaderEmitsInfoAndSamples() {
    var receivedSampleRate = 0
    var receivedSampleCount = 0

    FakeAudioFileReader().streamAudioFile(
      path = "fake.wav",
      onInfo = { receivedSampleRate = it.sampleRate },
      onSamples = { receivedSampleCount = it.size },
    )

    assertEquals(44100, receivedSampleRate)
    assertEquals(4, receivedSampleCount)
  }

  @Test
  fun pieceLearningAdvancesByNoteOrderAndWaitsForClosePitchCorrection() =
    runBlocking {
      val capture = FakeAudioCapture()
      val tonePlayer = FakeTonePlayer()
      val learningViewModel =
        createViewModel(
          capture,
          tonePlayer,
          playbackWaitScale = 1f,
          expectedNoteDetector = PieceLearningNearMissDetector(),
        )
      val song =
        ShakuhachiSong(
          id = "piece-learning-order",
          title = "Piece Learning Order",
          notes =
            listOf(
              ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 16),
              ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 1),
              ShakuhachiNoteWithRegister(ShakuhachiNote.REST, ShakuhachiRegister.OTSU, noteDuration = 16),
              ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, noteDuration = 8),
            ),
        )
      learningViewModel.selectSong(song)
      withTimeout(1000) { while (learningViewModel.uiState.value.selectedSong != song) delay(5) }
      learningViewModel.setPieceLearningMode(true)
      learningViewModel.toggleMicrophone()
      withTimeout(1000) { while (!learningViewModel.uiState.value.isMicrophoneEnabled) delay(5) }

      fun emitPitch(
        value: Float,
        timestamp: Long,
      ) {
        capture.audioSamples.value = AudioCapture.AudioSample(FloatArray(1024) { value }, 44100, timestamp)
      }

      emitPitch(0.1f, 1)
      withTimeout(1000) { while (learningViewModel.uiState.value.playAlongNoteIndex != 1) delay(5) }

      emitPitch(0.1f, 2)
      delay(40)
      assertEquals(1, learningViewModel.uiState.value.playAlongNoteIndex)

      repeat(4) { index ->
        emitPitch(0.2f, index.toLong() + 3)
        delay(15)
      }
      assertEquals(1, learningViewModel.uiState.value.playAlongNoteIndex)
      assertTrue(tonePlayer.playDurations.isEmpty())

      emitPitch(0.1f, 7)
      withTimeout(1000) { while (learningViewModel.uiState.value.playAlongNoteIndex != 3) delay(5) }
      emitPitch(0.1f, 8)
      withTimeout(1000) {
        while (learningViewModel.uiState.value.statusMessage != "Piece learning complete") delay(5)
      }
      assertEquals(3, learningViewModel.uiState.value.playAlongNoteIndex)
      learningViewModel.cleanup()
    }

  @Test
  fun pieceLearningRepeatsTargetThreeTimesAndCancelsCleanlyWhenDisabled() =
    runBlocking {
      val capture = FakeAudioCapture()
      val tonePlayer = FakeTonePlayer()
      val expectedDetector = WrongExpectedNoteDetector()
      val recoveryViewModel =
        createViewModel(
          capture,
          tonePlayer,
          1f,
          expectedNoteDetector = expectedDetector,
          recoveryWaitScale = 0.001f,
        )
      val song =
        ShakuhachiSong(
          id = "piece-recovery",
          title = "Recovery",
          notes = listOf(ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 1)),
        )
      recoveryViewModel.selectSong(song)
      withTimeout(1000) { while (recoveryViewModel.uiState.value.selectedSong != song) delay(5) }
      recoveryViewModel.setPieceLearningMode(true)
      recoveryViewModel.toggleMicrophone()
      withTimeout(1000) { while (!recoveryViewModel.uiState.value.isMicrophoneEnabled) delay(5) }
      repeat(3) { index ->
        capture.audioSamples.value = AudioCapture.AudioSample(FloatArray(1024) { 0.2f }, 44100, index.toLong() + 1)
        delay(15)
      }
      withTimeout(1000) { while (tonePlayer.playDurations.isEmpty()) delay(5) }
      recoveryViewModel.pausePlaying()
      val firstToneCount = tonePlayer.playDurations.size
      delay(100)
      assertEquals(firstToneCount, tonePlayer.playDurations.size)
      assertTrue(recoveryViewModel.uiState.value.isMicrophoneEnabled)
      recoveryViewModel.setPieceLearningMode(false)
      assertEquals(false, recoveryViewModel.uiState.value.isPieceLearningMode)
      assertTrue(recoveryViewModel.uiState.value.isMicrophoneEnabled)
      recoveryViewModel.toggleMicrophone()
      withTimeout(1000) { while (recoveryViewModel.uiState.value.isMicrophoneEnabled) delay(5) }
      recoveryViewModel.cleanup()
    }

  @Test
  fun changingSongDuringRecoveryStopsMicrophoneAndCancelsRemainingRepeats() =
    runBlocking {
      val capture = FakeAudioCapture()
      val tonePlayer = FakeTonePlayer()
      val recoveryViewModel =
        createViewModel(
          capture,
          tonePlayer,
          1f,
          expectedNoteDetector = WrongExpectedNoteDetector(),
          recoveryWaitScale = 0.001f,
        )
      val song =
        ShakuhachiSong(
          id = "piece-recovery-change",
          title = "Recovery",
          notes = listOf(ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 1)),
        )
      recoveryViewModel.selectSong(song)
      withTimeout(1000) { while (recoveryViewModel.uiState.value.selectedSong != song) delay(5) }
      recoveryViewModel.setPieceLearningMode(true)
      recoveryViewModel.toggleMicrophone()
      withTimeout(1000) { while (!recoveryViewModel.uiState.value.isMicrophoneEnabled) delay(5) }
      repeat(3) { index ->
        capture.audioSamples.value = AudioCapture.AudioSample(FloatArray(1024) { 0.2f }, 44100, index.toLong() + 1)
        delay(15)
      }
      withTimeout(1000) { while (tonePlayer.playDurations.isEmpty()) delay(5) }
      val newSong = song.copy(id = "new-song", title = "New song")
      recoveryViewModel.selectSong(newSong)
      withTimeout(1000) {
        while (recoveryViewModel.uiState.value.selectedSong != newSong ||
          recoveryViewModel.uiState.value.isMicrophoneEnabled
        ) {
          delay(5)
        }
      }
      val emittedTones = tonePlayer.playDurations.size
      delay(100)
      assertEquals(emittedTones, tonePlayer.playDurations.size)
      recoveryViewModel.cleanup()
    }

  @Test
  fun pieceLearningRepeatsTargetThreeTimesThenRestartsAfterWait() =
    runBlocking {
      val capture = FakeAudioCapture()
      val tonePlayer = FakeTonePlayer()
      val recoveryViewModel =
        createViewModel(
          capture,
          tonePlayer,
          1f,
          expectedNoteDetector = WrongExpectedNoteDetector(),
          recoveryWaitScale = 0.001f,
        )
      val song =
        ShakuhachiSong(
          id = "piece-recovery-complete",
          title = "Recovery",
          notes = listOf(ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 1)),
        )
      recoveryViewModel.selectSong(song)
      withTimeout(1000) { while (recoveryViewModel.uiState.value.selectedSong != song) delay(5) }
      recoveryViewModel.setPieceLearningMode(true)
      recoveryViewModel.toggleMicrophone()
      withTimeout(1000) { while (!recoveryViewModel.uiState.value.isMicrophoneEnabled) delay(5) }
      repeat(3) { index ->
        capture.audioSamples.value = AudioCapture.AudioSample(FloatArray(1024) { 0.2f }, 44100, index.toLong() + 1)
        delay(15)
      }
      withTimeout(2000) { while (tonePlayer.playDurations.size < 3) delay(5) }
      withTimeout(3000) {
        while (recoveryViewModel.uiState.value.statusMessage != "Restarted from selected note") delay(5)
      }
      assertEquals(3, tonePlayer.playDurations.size)
      assertEquals(0, recoveryViewModel.uiState.value.playAlongNoteIndex)
      recoveryViewModel.toggleMicrophone()
      withTimeout(1000) { while (recoveryViewModel.uiState.value.isMicrophoneEnabled) delay(5) }
      recoveryViewModel.cleanup()
    }

  @Test
  fun pieceLearningDefaultsToFirstPlayableNoteAndAllowsSelection() =
    runBlocking {
      val notes =
        listOf(
          ShakuhachiNoteWithRegister(ShakuhachiNote.REST, ShakuhachiRegister.OTSU, noteDuration = 1),
          ShakuhachiNoteWithRegister(ShakuhachiNote.PHRASE_END, ShakuhachiRegister.OTSU, noteDuration = 0),
          ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 1),
          ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, noteDuration = 1),
        )
      val song = ShakuhachiSong(id = "piece-learning", title = "Piece", notes = notes)
      viewModel.selectSong(song)
      withTimeout(1000) { while (viewModel.uiState.value.selectedSong != song) delay(5) }
      viewModel.setPieceLearningMode(true)
      assertEquals(2, viewModel.uiState.value.pieceLearningStartIndex)
      viewModel.onNoteClicked(3)
      delay(20)
      viewModel.setPieceLearningStartAtCurrentNote()
      assertEquals(3, viewModel.uiState.value.pieceLearningStartIndex)
      viewModel.setPieceLearningMode(false)
      assertTrue(!viewModel.uiState.value.isPieceLearningMode)
    }

  @Test
  fun bpmIsBoundedToSupportedTempoRange() {
    viewModel.setBpm(0)
    assertEquals(20, viewModel.uiState.value.bpm)

    viewModel.setBpm(240)
    assertEquals(120, viewModel.uiState.value.bpm)
  }

  @Test
  fun loopRangeUsesSelectedPlayableNotesAndCanBeCleared() =
    runBlocking {
      val notes =
        listOf(ShakuhachiNote.RO, ShakuhachiNote.TSU, ShakuhachiNote.RE)
          .map { ShakuhachiNoteWithRegister(it, ShakuhachiRegister.OTSU, noteDuration = 1) }
      val song = ShakuhachiSong(id = "loop-song", title = "Loop", notes = notes)
      viewModel.selectSong(song)
      withTimeout(1000) {
        while (viewModel.uiState.value.selectedSong != song) delay(5)
      }

      viewModel.onNoteClicked(1)
      delay(20)
      viewModel.setLoopStart()
      viewModel.onNoteClicked(2)
      delay(20)
      viewModel.setLoopEnd()
      assertEquals(1, viewModel.uiState.value.loopStartIndex)
      assertEquals(2, viewModel.uiState.value.loopEndIndex)

      viewModel.clearLoop()
      assertEquals(null, viewModel.uiState.value.loopStartIndex)
      assertEquals(null, viewModel.uiState.value.loopEndIndex)
    }

  @Test
  fun loopPointsCanBeChosenFromLongPressedNoteIndices() =
    runBlocking {
      val notes =
        listOf(ShakuhachiNote.RO, ShakuhachiNote.REST, ShakuhachiNote.TSU, ShakuhachiNote.PHRASE_END)
          .map { ShakuhachiNoteWithRegister(it, ShakuhachiRegister.OTSU, noteDuration = 1) }
      val song = ShakuhachiSong(id = "loop-note-points", title = "Loop note points", notes = notes)
      viewModel.selectSong(song)
      withTimeout(1000) {
        while (viewModel.uiState.value.selectedSong != song) delay(5)
      }

      viewModel.setLoopStartAt(2)
      viewModel.setLoopEndAt(2)
      assertEquals(2, viewModel.uiState.value.loopStartIndex)
      assertEquals(2, viewModel.uiState.value.loopEndIndex)
      assertEquals(0, viewModel.uiState.value.currentNoteIndex)

      viewModel.setLoopStartAt(1)
      viewModel.setLoopEndAt(3)
      assertEquals(2, viewModel.uiState.value.loopStartIndex)
      assertEquals(2, viewModel.uiState.value.loopEndIndex)

      viewModel.clearLoop()
      assertEquals(null, viewModel.uiState.value.loopStartIndex)
      assertEquals(null, viewModel.uiState.value.loopEndIndex)
    }

  @Test
  fun playbackRepeatsSelectedLoopAndStopsOnNavigation() =
    runBlocking {
      val notes =
        listOf(ShakuhachiNote.RO, ShakuhachiNote.TSU, ShakuhachiNote.RE)
          .map { ShakuhachiNoteWithRegister(it, ShakuhachiRegister.OTSU, noteDuration = 1) }
      val song = ShakuhachiSong(id = "loop-playback", title = "Loop playback", notes = notes)
      viewModel.selectSong(song)
      withTimeout(1000) {
        while (viewModel.uiState.value.selectedSong != song) delay(5)
      }
      viewModel.onNoteClicked(1)
      delay(20)
      viewModel.setLoopStart()
      viewModel.onNoteClicked(2)
      delay(20)
      viewModel.setLoopEnd()
      viewModel.playSongByMachine()

      withTimeout(3000) {
        while (viewModel.uiState.value.currentNoteIndex != 2) delay(10)
      }
      withTimeout(3000) {
        while (viewModel.uiState.value.currentNoteIndex != 1) delay(10)
      }
      assertTrue(viewModel.uiState.value.currentNoteIndex in 1..2)
      viewModel.backToSelection()
      withTimeout(1000) {
        while (!viewModel.uiState.value.showSongSelection || viewModel.uiState.value.isPlaying) delay(5)
      }
    }

  @Test
  fun phraseBreathIsShownInEveryToneStyleWithoutChangingSourceSong() =
    runBlocking {
      val note = ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 49)
      val phraseEnd = ShakuhachiNoteWithRegister(ShakuhachiNote.PHRASE_END, ShakuhachiRegister.OTSU, noteDuration = 0)
      val song = ShakuhachiSong(id = "phrase-song", title = "Phrase song", notes = listOf(note, phraseEnd))

      viewModel.selectSong(song)
      withTimeout(1000) {
        while (viewModel.uiState.value.selectedSong != song) delay(5)
      }
      assertEquals(
        listOf(49, 8),
        viewModel.uiState.value.songNotes
          .map { it.noteDuration },
      )
      viewModel.setSongToneStyle(SongToneStyle.INTERPRETIVE)
      assertEquals(
        listOf(49, 8),
        viewModel.uiState.value.songNotes
          .map { it.noteDuration },
      )
      viewModel.setSongToneStyle(SongToneStyle.NEUTRAL)

      assertEquals(
        listOf(49, 8),
        viewModel.uiState.value.songNotes
          .map { it.noteDuration },
      )
      assertEquals(
        listOf(note, phraseEnd),
        viewModel.uiState.value.selectedSong
          ?.notes,
      )
      viewModel.cleanup()
    }

  @Test
  fun explicitBreathShortensSoundWithoutMovingTheNextOnsetAtNormalAndAcceleratedPlayback() =
    runBlocking {
      val breathSong =
        ShakuhachiSong(
          id = "breath-timing",
          title = "Breath timing",
          notes =
            listOf(
              ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 8),
              ShakuhachiNoteWithRegister(ShakuhachiNote.REST, ShakuhachiRegister.OTSU, 0, breathPause = true),
              ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 4),
            ),
        )

      listOf(1f, 0.25f).forEach { waitScale ->
        val player = if (waitScale == 1f) tonePlayer else FakeTonePlayer()
        val playbackViewModel =
          if (waitScale == 1f) viewModel else createViewModel(FakeAudioCapture(), player, waitScale)
        try {
          playbackViewModel.selectSong(breathSong)
          withTimeout(1000) {
            while (playbackViewModel.uiState.value.selectedSong != breathSong) delay(5)
          }
          playbackViewModel.playSongByMachine()
          withTimeout(5000) {
            while (player.playCallTimes.size < 2) delay(5)
          }

          val actualOnsetGap =
            (player.playCallTimes[0].elapsedNow() - player.playCallTimes[1].elapsedNow()).inWholeMilliseconds
          val expectedOnsetGap = (breathSong.durationMsAt(0.0, 8.0, 80f) * waitScale).toLong()
          assertTrue(abs(actualOnsetGap - expectedOnsetGap) < 100L, "Next onset moved: $actualOnsetGap ms")
          assertEquals(1312L, player.playDurations.first())
        } finally {
          playbackViewModel.cleanup()
        }
      }
    }

  @Test
  fun heroMachinePlaybackWaitsForLeadingSourceSilence() =
    runBlocking {
      val leadingSilenceSong =
        ShakuhachiSong(
          id = "leading-silence",
          title = "Leading silence",
          notes = listOf(ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 4)),
          kinkoScoreTiming = KinkoScoreTiming(listOf(KinkoNoteTiming(4, 4)), emptyList()),
        )
      val player = FakeTonePlayer()
      val playbackViewModel = createViewModel(FakeAudioCapture(), player, 1f)
      val playbackStartedAt = TimeSource.Monotonic.markNow()

      try {
        playbackViewModel.selectSong(leadingSilenceSong)
        withTimeout(1000) {
          while (playbackViewModel.uiState.value.selectedSong != leadingSilenceSong) delay(5)
        }
        playbackViewModel.playSongByMachine()
        withTimeout(2000) {
          while (!playbackViewModel.uiState.value.isPlaybackInPause || playbackViewModel.uiState.value.playbackProgress <= 0f) delay(5)
        }
        assertTrue(player.playCallTimes.isEmpty())
        withTimeout(2000) {
          while (player.playCallTimes.isEmpty()) delay(5)
        }

        assertTrue(playbackStartedAt.elapsedNow().inWholeMilliseconds >= 650L)
      } finally {
        playbackViewModel.cleanup()
      }
    }

  @Test
  fun challengeScoresOnlyTheDurationPlayedCorrectly() =
    runBlocking {
      val song =
        ShakuhachiSong(
          id = "challenge-partial-note",
          title = "Partial note",
          notes =
            listOf(
              ShakuhachiNoteWithRegister(
                ShakuhachiNote.RO,
                ShakuhachiRegister.OTSU,
                noteDuration = 8,
                measuredDurationMs = 2000L,
              ),
              ShakuhachiNoteWithRegister(
                ShakuhachiNote.REST,
                ShakuhachiRegister.OTSU,
                noteDuration = 8,
                measuredDurationMs = 2000L,
              ),
            ),
          initialTempoBpm = 100f,
        )
      val capture = FakeAudioCapture()
      val reader =
        object : MidiResourceReader {
          override fun getMidiFilesFromResources(): List<String> = emptyList()

          override fun readFileAsBytes(filePath: String): ByteArray =
            if (filePath == "bundled-songs.json" || filePath == "imported-notation-index.json") "[]".encodeToByteArray() else ByteArray(0)
        }
      val challenge =
        ChallengeViewModel(
          capture,
          GoertzelNoteDetector(),
          InMemoryAppPreferences(),
          ShakuhachiSongDatabase(MidiShakuConverter(MidiParser(reader))),
          InMemorySavedSongStorage(),
          InMemorySongShareService(),
          FakeTonePlayer(),
          countdownDurationMs = 0L,
          processingDispatcher = Dispatchers.Unconfined,
        )
      try {
        challenge.selectSong(song)
        withTimeout(3000) { challenge.uiState.first { it.selectedSong == song } }
        challenge.playSongByMachine()
        withTimeout(3000) { challenge.uiState.first { it.playbackNoteIndex == 0 } }
        var sequence = 0L
        val tone = FloatArray(4096) { index -> 0.25f * sin(2.0 * PI * 293.66 * index / 44100.0).toFloat() }
        val silence = FloatArray(4096)
        withTimeout(12000) {
          while (challenge.uiState.value.isPlaying) {
            val state = challenge.uiState.value
            val samples =
              when (state.playbackNoteIndex) {
                0 -> if (state.playbackProgress < 0.2f) tone else silence
                1 -> if (state.playbackProgress < 0.2f) silence else tone
                else -> silence
              }
            capture.audioSamples.value = AudioCapture.AudioSample(samples, 44100, ++sequence)
            delay(20)
          }
        }

        val noteAccuracy =
          challenge.uiState.value.noteAccuracy
            .getValue(0)
        val restAccuracy =
          challenge.uiState.value.noteAccuracy
            .getValue(1)
        assertTrue(noteAccuracy > 0f && noteAccuracy < 0.4f, "Expected note credit scaled by playback duration, got $noteAccuracy")
        assertTrue(restAccuracy > 0f && restAccuracy < 0.4f, "Expected rest credit scaled by playback duration, got $restAccuracy")
      } finally {
        challenge.cleanup()
      }
    }

  @Test
  fun challengeProgressUpdatePreservesDetectedPitch() =
    runBlocking {
      val song =
        ShakuhachiSong(
          id = "challenge-pitch-state",
          title = "Pitch state",
          notes = listOf(ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 8)),
        )
      val capture = FakeAudioCapture()
      val reader =
        object : MidiResourceReader {
          override fun getMidiFilesFromResources(): List<String> = emptyList()

          override fun readFileAsBytes(filePath: String): ByteArray =
            if (filePath == "bundled-songs.json" || filePath == "imported-notation-index.json") "[]".encodeToByteArray() else ByteArray(0)
        }
      val challenge =
        ChallengeViewModel(
          capture,
          GoertzelNoteDetector(),
          InMemoryAppPreferences(),
          ShakuhachiSongDatabase(MidiShakuConverter(MidiParser(reader))),
          InMemorySavedSongStorage(),
          InMemorySongShareService(),
          FakeTonePlayer(),
          countdownDurationMs = 0L,
          processingDispatcher = Dispatchers.Unconfined,
        )
      try {
        challenge.selectSong(song)
        withTimeout(3000) { challenge.uiState.first { it.selectedSong == song } }
        challenge.playSongByMachine()
        withTimeout(3000) { challenge.uiState.first { it.playbackNoteIndex == 0 } }

        val tone =
          FloatArray(4096) { index ->
            0.25f * sin(2.0 * PI * 293.66 * index / 44100.0).toFloat()
          }
        var sequence = 0L
        withTimeout(3000) {
          while (
            challenge.uiState.value.lastDetectedPitch == null ||
            (challenge.uiState.value.noteCorrectDurationProgress[0] ?: 0f) == 0f
          ) {
            capture.audioSamples.value = AudioCapture.AudioSample(tone, 44100, ++sequence)
            delay(20)
          }
        }

        assertTrue(challenge.uiState.value.lastDetectedPitch != null, "Detected pitch should remain visible")
        assertTrue((challenge.uiState.value.noteCorrectDurationProgress[0] ?: 0f) > 0f, "Correct-duration progress should update")
      } finally {
        challenge.cleanup()
      }
    }

  @Test
  fun challengeMachinePlaybackWaitsForLeadingSourceSilenceAfterCountdown() =
    runBlocking {
      val leadingSilenceSong =
        ShakuhachiSong(
          id = "challenge-leading-silence",
          title = "Challenge leading silence",
          notes = listOf(ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 4)),
          kinkoScoreTiming = KinkoScoreTiming(listOf(KinkoNoteTiming(4, 4)), emptyList()),
        )
      val player = FakeTonePlayer()
      val capture = FakeAudioCapture()
      val reader =
        object : MidiResourceReader {
          override fun getMidiFilesFromResources(): List<String> = emptyList()

          override fun readFileAsBytes(filePath: String): ByteArray =
            if (filePath == "bundled-songs.json" || filePath == "imported-notation-index.json") "[]".encodeToByteArray() else ByteArray(0)
        }
      val challengeViewModel =
        ChallengeViewModel(
          capture,
          GoertzelNoteDetector(),
          InMemoryAppPreferences(),
          ShakuhachiSongDatabase(MidiShakuConverter(MidiParser(reader))),
          InMemorySavedSongStorage(),
          InMemorySongShareService(),
          player,
        )
      val playbackStartedAt = TimeSource.Monotonic.markNow()

      try {
        challengeViewModel.selectSong(leadingSilenceSong)
        withTimeout(3000) {
          while (challengeViewModel.uiState.value.selectedSong != leadingSilenceSong) delay(5)
        }
        challengeViewModel.playSongByMachine()
        withTimeout(7000) {
          while (!challengeViewModel.uiState.value.isPlaybackInPause || challengeViewModel.uiState.value.playbackProgress < 0.4f) delay(5)
        }
        val pausedProgress = challengeViewModel.uiState.value.playbackProgress
        challengeViewModel.pausePlaying()
        withTimeout(1000) {
          while (challengeViewModel.uiState.value.isPlaying || capture.captureState.value != AudioCapture.CaptureState.IDLE) delay(5)
        }
        assertTrue(player.playCallTimes.isEmpty())
        val resumedAt = TimeSource.Monotonic.markNow()
        challengeViewModel.playSongByMachine()
        withTimeout(2000) {
          while (challengeViewModel.uiState.value.playbackProgress <= pausedProgress) delay(5)
        }
        assertEquals(0, challengeViewModel.uiState.value.countdownSeconds)
        withTimeout(1000) { while (capture.startCount < 2) delay(5) }
        capture.audioSamples.value =
          AudioCapture.AudioSample(
            FloatArray(4096) { index -> 0.25f * sin(2.0 * PI * 293.66 * index / 44100.0).toFloat() },
            44100,
            1L,
          )
        delay(50)
        assertTrue(0 !in challengeViewModel.uiState.value.noteCorrectDurationProgress)
        withTimeout(2000) {
          while (player.playCallTimes.isEmpty()) delay(5)
        }

        assertTrue(playbackStartedAt.elapsedNow().inWholeMilliseconds >= 5500L)
        assertTrue(resumedAt.elapsedNow().inWholeMilliseconds in 200L..700L)
      } finally {
        challengeViewModel.cleanup()
      }
    }

  @Test
  fun outputLatencyDoesNotAddSilenceBetweenSongNotes() =
    runBlocking {
      tonePlayer.outputLatencyMs = 250L
      val note = ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 1)
      val song = ShakuhachiSong(id = "timed-song", title = "Timed song", notes = listOf(note, note))

      try {
        viewModel.selectSong(song)
        withTimeout(1000) {
          while (viewModel.uiState.value.selectedSong != song) delay(5)
        }
        viewModel.playSongByMachine()
        withTimeout(2000) {
          while (tonePlayer.playCallTimes.size < 2) delay(5)
        }

        val gapMs =
          (tonePlayer.playCallTimes[0].elapsedNow() - tonePlayer.playCallTimes[1].elapsedNow()).inWholeMilliseconds
        assertTrue(gapMs < 350L, "Output latency should not extend each note interval; measured gap: ${gapMs}ms")
      } finally {
        viewModel.cleanup()
      }
    }

  @Test
  fun wavImportCreatesSourceBoundLocalDraftForAnnotationReview() =
    runBlocking {
      val storage = FakeAnnotationDraftStorage()
      val importViewModel =
        createViewModel(
          FakeAudioCapture(),
          FakeTonePlayer(),
          1f,
          annotationDraftStorage = storage,
        )

      try {
        importViewModel.importFile("recording.wav", "practice.wav")
        withTimeout(1000) {
          while (!importViewModel.uiState.value.showAnnotationWorkspace) delay(5)
        }

        val state = importViewModel.uiState.value
        val draftId = checkNotNull(state.annotationDraftId)
        val draft = checkNotNull(storage.load(draftId))
        assertFalse(state.showNotationEditor)
        assertEquals("practice.wav", draft.title)
        assertEquals("0123456789abcdef", draft.sourceFingerprint)
        assertEquals(emptyList(), draft.generatedEvents)
        assertEquals(emptyList(), draft.reviewedEvents)
      } finally {
        importViewModel.cleanup()
      }
    }

  @Test
  fun stringInputUpdatesNotationPreviewAsNotationChanges() {
    viewModel.setSongStringInput("乙ロ")
    assertEquals(1, viewModel.uiState.value.notationPreviewNotes.size)
    assertEquals(null, viewModel.uiState.value.notationEditorError)

    viewModel.setSongStringInput("乙ロツ")
    assertEquals(2, viewModel.uiState.value.notationPreviewNotes.size)
  }

  @Test
  fun pausingGuideTemporarilyExcludesPausedSamplesFromTheTake() =
    runBlocking {
      val capture = FakeAudioCapture()
      val storage = FakePerformanceTakeStorage()
      val takeViewModel = createViewModel(capture, FakeTonePlayer(), 1f, performanceTakeStorage = storage)
      val song =
        ShakuhachiSong(
          id = "paused-take-song",
          title = "Paused take",
          notes = listOf(ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 8)),
        )
      takeViewModel.selectSong(song)
      withTimeout(1000) { while (takeViewModel.uiState.value.selectedSong != song) delay(5) }
      takeViewModel.startPerformanceTake()
      withTimeout(1000) { while (!takeViewModel.uiState.value.isRecordingTake) delay(5) }
      capture.emitSample(AudioCapture.AudioSample(FloatArray(4410) { 0.2f }, 44100, 1L))
      takeViewModel.playSongByMachine()
      withTimeout(1000) { while (!takeViewModel.uiState.value.isPlaying) delay(5) }
      takeViewModel.pausePlaying()
      withTimeout(1000) { while (takeViewModel.uiState.value.isPlaying) delay(5) }
      capture.emitSample(AudioCapture.AudioSample(FloatArray(4410) { 0.2f }, 44100, 2L))
      takeViewModel.playSongByMachine()
      withTimeout(1000) { while (!takeViewModel.uiState.value.isPlaying) delay(5) }
      capture.emitSample(AudioCapture.AudioSample(FloatArray(4410) { 0.2f }, 44100, 3L))
      takeViewModel.stopPerformanceTake()
      withTimeout(1000) { while (takeViewModel.uiState.value.isSavingPerformanceTake) delay(5) }

      assertEquals(200L, storage.take?.durationMs)
      takeViewModel.stopPlaying()
      takeViewModel.cleanup()
    }

  @Test
  fun unsavedTakeRemainsReplayableAfterLocalStorageFailure() =
    runBlocking {
      val capture = FakeAudioCapture()
      val player = FakeTonePlayer()
      val storage = FakePerformanceTakeStorage().apply { failSave = true }
      val takeViewModel = createViewModel(capture, player, 0f, performanceTakeStorage = storage)
      val song =
        ShakuhachiSong(
          id = "failed-save-song",
          title = "Failed save",
          notes = listOf(ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 1)),
        )
      takeViewModel.selectSong(song)
      withTimeout(1000) { while (takeViewModel.uiState.value.selectedSong != song) delay(5) }
      takeViewModel.startPerformanceTake()
      withTimeout(1000) { while (!takeViewModel.uiState.value.isRecordingTake) delay(5) }
      capture.emitSample(AudioCapture.AudioSample(FloatArray(4410) { 0.2f }, 44100, 1L))
      takeViewModel.stopPerformanceTake()
      withTimeout(5000) { while (takeViewModel.uiState.value.errorTitle == null) delay(5) }
      assertTrue(takeViewModel.uiState.value.hasPerformanceTake)
      assertEquals(null, storage.take)
      val otherSong = ShakuhachiSong(id = "other-song", title = "Other", notes = song.notes)
      takeViewModel.selectSong(otherSong)
      withTimeout(1000) { while (takeViewModel.uiState.value.selectedSong != otherSong) delay(5) }
      takeViewModel.selectSong(song)
      withTimeout(1000) { while (takeViewModel.uiState.value.selectedSong != song) delay(5) }
      assertTrue(takeViewModel.uiState.value.hasPerformanceTake)

      takeViewModel.replayPerformanceTake()
      withTimeout(1000) { while (player.startedTake == null) delay(5) }
      takeViewModel.cleanup()
    }

  @Test
  fun deniedPermissionDoesNotLeaveADeferredRecordingRequest() =
    runBlocking {
      val capture = FakeAudioCapture().apply { permissionGranted = false }
      val takeViewModel = createViewModel(capture, FakeTonePlayer(), 1f, performanceTakeStorage = FakePerformanceTakeStorage())
      val song =
        ShakuhachiSong(
          id = "permission-song",
          title = "Permission",
          notes = listOf(ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 1)),
        )
      takeViewModel.selectSong(song)
      withTimeout(1000) { while (takeViewModel.uiState.value.selectedSong != song) delay(5) }

      takeViewModel.startPerformanceTake()
      withTimeout(1000) { while (!takeViewModel.uiState.value.showPermissionDialog) delay(5) }
      capture.permissionGranted = true
      takeViewModel.toggleMicrophone()
      withTimeout(1000) { while (!takeViewModel.uiState.value.isMicrophoneEnabled) delay(5) }
      assertEquals(false, takeViewModel.uiState.value.isRecordingTake)

      takeViewModel.startPerformanceTake()
      assertTrue(takeViewModel.uiState.value.isRecordingTake)
      takeViewModel.cleanup()
    }

  @Test
  fun recordsOnTheExistingMicrophoneStreamAndReplaysWithoutChangingTheScoreTiming() =
    runBlocking {
      val capture = FakeAudioCapture()
      val player = FakeTonePlayer()
      val storage = FakePerformanceTakeStorage()
      val takeViewModel = createViewModel(capture, player, 0f, performanceTakeStorage = storage)
      val song =
        ShakuhachiSong(
          id = "recorded-song",
          title = "Recorded",
          notes = listOf(ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 1)),
        )
      takeViewModel.selectSong(song)
      withTimeout(1000) { while (takeViewModel.uiState.value.selectedSong != song) delay(5) }

      takeViewModel.startPerformanceTake()
      withTimeout(1000) { while (!takeViewModel.uiState.value.isRecordingTake) delay(5) }
      capture.emitSample(AudioCapture.AudioSample(FloatArray(4410) { 0.2f }, 44100, 1L))
      takeViewModel.stopPerformanceTake()
      withTimeout(1000) { while (takeViewModel.uiState.value.isSavingPerformanceTake) delay(5) }

      assertEquals(1, capture.startCount)
      assertEquals(0, storage.take?.startNoteIndex)
      assertEquals(100L, storage.take?.durationMs)
      assertTrue(takeViewModel.uiState.value.hasPerformanceTake)
      takeViewModel.setPerformanceTakeMix(0.75f)
      takeViewModel.replayPerformanceTake()
      withTimeout(1000) { while (player.startedTake == null) delay(5) }
      withTimeout(1000) { while (player.playDurations.isEmpty()) delay(5) }
      assertEquals(0.75f, player.lastTakeMix)
      assertTrue(player.playDurations.first() in 99L..100L)
      assertEquals(1, capture.startCount)

      takeViewModel.stopPlaying()
      takeViewModel.cleanup()
    }

  @Test
  fun sourceTimedMidiTakeReplayHandlesStartAndMidNoteWithInteriorGaps() =
    runBlocking {
      val noteTimings =
        listOf(
          KinkoNoteTiming(onsetInSixteenths = 0, durationInSixteenths = 4),
          KinkoNoteTiming(onsetInSixteenths = 4, durationInSixteenths = 4),
          KinkoNoteTiming(onsetInSixteenths = 12, durationInSixteenths = 4),
        )
      val scoreTiming = KinkoScoreTiming(noteTimings = noteTimings, beatPoints = emptyList())
      for (startNoteIndex in 0..1) {
        val startProgress = if (startNoteIndex == 0) 0f else 0.5f
        val song =
          ShakuhachiSong(
            id = "source-timed-midi-$startNoteIndex",
            title = "Source-timed MIDI",
            notes =
              listOf(
                ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 4),
                ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, noteDuration = 4),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.OTSU, noteDuration = 4),
              ),
            kinkoScoreTiming = scoreTiming,
          )
        val performanceTake =
          PerformanceTake(
            songId = song.id,
            sampleRate = 44100,
            startNoteIndex = startNoteIndex,
            startNoteProgress = startProgress,
            samples = ShortArray(66_150),
          )
        val storage = FakePerformanceTakeStorage().apply { take = performanceTake }
        val player = FakeTonePlayer()
        val takeViewModel =
          createViewModel(
            audioCapture = FakeAudioCapture(),
            tonePlayer = player,
            playbackWaitScale = 0f,
            performanceTakeStorage = storage,
          )

        try {
          takeViewModel.setBpm(80)
          takeViewModel.selectSong(song)
          withTimeout(1000) {
            while (
              takeViewModel.uiState.value.selectedSong
                ?.id != song.id
            ) {
              delay(5)
            }
          }
          takeViewModel.replayPerformanceTake()
          withTimeout(1000) {
            while (player.startedTake == null || player.playDurations.isEmpty()) delay(5)
          }

          val firstTiming = noteTimings[startNoteIndex]
          val lastTiming = noteTimings.last()
          val startInSixteenths = firstTiming.onsetInSixteenths.toDouble()
          val scoreEndInSixteenths = (lastTiming.onsetInSixteenths + lastTiming.durationInSixteenths).toDouble()
          val firstNoteDurationMs =
            song.durationMsAt(startInSixteenths, firstTiming.durationInSixteenths.toDouble(), 80f).toDouble()
          val remainingScoreDurationMs =
            song.durationMsAt(
              startInSixteenths,
              scoreEndInSixteenths - startInSixteenths,
              80f,
            ) - firstNoteDurationMs * startProgress
          val expectedPlaybackScale = (performanceTake.durationMs / remainingScoreDurationMs).toFloat()
          val expectedNoteDurationMs = (firstNoteDurationMs.toFloat() * expectedPlaybackScale).toLong()
          val expectedFirstToneDurationMs =
            expectedNoteDurationMs - (expectedNoteDurationMs * startProgress).toLong()
          assertEquals(performanceTake, player.startedTake)
          assertEquals(expectedFirstToneDurationMs, player.playDurations.first())
        } finally {
          takeViewModel.cleanup()
        }
      }
    }

  @Test
  fun captureInterruptionFinalizesAndPersistsTheTake() =
    runBlocking {
      val capture = FakeAudioCapture()
      val storage = FakePerformanceTakeStorage()
      val takeViewModel = createViewModel(capture, FakeTonePlayer(), 1f, performanceTakeStorage = storage)
      val song =
        ShakuhachiSong(
          id = "interrupted-take-song",
          title = "Interrupted take",
          notes = listOf(ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 1)),
        )
      takeViewModel.selectSong(song)
      withTimeout(1000) { while (takeViewModel.uiState.value.selectedSong != song) delay(5) }
      takeViewModel.startPerformanceTake()
      withTimeout(1000) { while (!takeViewModel.uiState.value.isRecordingTake) delay(5) }
      capture.emitSample(AudioCapture.AudioSample(FloatArray(1024) { 0.2f }, 44100, 1L))
      capture.captureState.value = AudioCapture.CaptureState.ERROR

      withTimeout(1000) {
        while (storage.take == null || !takeViewModel.uiState.value.hasPerformanceTake) delay(5)
      }
      assertEquals(false, takeViewModel.uiState.value.isRecordingTake)
      assertTrue(takeViewModel.uiState.value.hasPerformanceTake)
      takeViewModel.cleanup()
    }

  @Test
  fun unavailableAudioOutputIsReportedBeforePlaybackStarts() =
    runBlocking {
      tonePlayer.prepareResult = Result.failure(IllegalStateException("Device unavailable"))
      val song =
        ShakuhachiSong(
          id = "no-audio-output",
          title = "No audio output",
          notes = listOf(ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 1)),
        )

      try {
        viewModel.selectSong(song)
        withTimeout(1000) {
          while (
            viewModel.uiState.value.selectedSong
              ?.id != song.id ||
            viewModel.uiState.value.errorTitle == null
          ) {
            delay(5)
          }
        }

        assertEquals(TONE_OUTPUT_FAILURE_TITLE, viewModel.uiState.value.errorTitle)
        assertTrue(
          viewModel.uiState.value.errorMessage
            ?.contains("speaker or headphones") == true,
        )
        viewModel.playSongByMachine()
        assertFalse(viewModel.uiState.value.isPlaying)
        assertTrue(tonePlayer.playCallTimes.isEmpty())
      } finally {
        viewModel.cleanup()
      }
    }

  @Test
  fun cleanupStopsToneAndReleasesCapture() {
    viewModel.cleanup()

    assertEquals(1, tonePlayer.stopCount)
    assertEquals(1, audioCapture.releaseCount)
  }

  @Test
  fun testNotationSetting() {
    assertEquals(TimingNotation.KINKO_DOTS, viewModel.uiState.value.notation.timingNotation)
    assertEquals(NoteGlyphSet.KINKO_KANA, viewModel.uiState.value.notation.noteGlyphSet)
    assertEquals(RegisterGlyphSet.KANJI, viewModel.uiState.value.notation.registerGlyphSet)
    assertEquals(CardSize.SEMI_PROPORTIONAL, viewModel.uiState.value.notation.cardSize)
  }
}

private class FakeAnnotationDraftStorage : AnnotationDraftStorage {
  private val drafts = mutableMapOf<String, AudioAnnotationDraft>()

  override fun copyRecording(
    sourcePath: String,
    displayName: String,
  ): AnnotationDraftSource =
    AnnotationDraftSource(
      id = "draft_test",
      title = displayName,
      audioPath = "/private/draft_test.wav",
      sourceFingerprint = "0123456789abcdef",
    )

  override fun load(id: String): AudioAnnotationDraft? = drafts[id]

  override fun loadAll(): List<AudioAnnotationDraft> = drafts.values.sortedByDescending { draft -> draft.updatedAtEpochMs }

  override fun loadLatest(): AudioAnnotationDraft? = drafts.values.maxByOrNull { draft -> draft.updatedAtEpochMs }

  override fun save(draft: AudioAnnotationDraft) {
    drafts[draft.id] = draft
  }
}
