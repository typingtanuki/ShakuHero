package com.shaku.hero.viewmodel

import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.GoertzelNoteDetector
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.data.AudioFileReader
import com.shaku.hero.data.AudioStreamInfo
import com.shaku.hero.data.InMemoryAppPreferences
import com.shaku.hero.data.InMemorySavedSongStorage
import com.shaku.hero.data.InMemorySongShareService
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiResourceReader
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.ShakuhachiSongDatabase
import com.shaku.hero.data.notation.CardSize
import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.notation.RegisterGlyphSet
import com.shaku.hero.data.notation.TimingNotation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class FakeAudioCapture : AudioCapture {
  var releaseCount = 0
  override val captureState = MutableStateFlow(AudioCapture.CaptureState.IDLE)
  override val audioSamples = MutableStateFlow(AudioCapture.AudioSample(FloatArray(0), 44100, 0L))

  override suspend fun startCapture(
    sampleRate: Int,
    bufferSize: Int,
  ) = true

  override suspend fun stopCapture() {}

  override suspend fun hasMicrophonePermission() = true

  override suspend fun requestMicrophonePermission() = true

  override fun release() {
    releaseCount++
  }
}

class FakeTonePlayer : TonePlayer {
  var stopCount = 0

  override fun playTone(
    frequency: Float,
    durationMs: Long,
    volume: Float,
    atariFrequency: Float?,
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
    atariOnAttack: Boolean,
  ) {}

  override fun stopTone() {
    stopCount++
  }
}

class FakeAudioFileReader : AudioFileReader {
  override fun streamAudioFile(
    path: String,
    onInfo: (AudioStreamInfo) -> Unit,
    onSamples: (FloatArray) -> Unit,
  ) {
    onInfo(AudioStreamInfo(sampleRate = 44100, channels = 1, durationMs = 1L))
    onSamples(floatArrayOf(0f, 0.25f, -0.25f, 0f))
  }
}

class HeroViewModelTest {
  private lateinit var viewModel: HeroViewModel
  private lateinit var audioCapture: FakeAudioCapture
  private lateinit var tonePlayer: FakeTonePlayer

  @BeforeTest
  fun setup() {
    val reader =
      object : MidiResourceReader {
        override fun getMidiFilesFromResources(): List<String> = emptyList()

        override fun readFileAsBytes(filePath: String): ByteArray = ByteArray(0)
      }
    val midiParser = MidiParser(reader)
    val midiShakuConverter = MidiShakuConverter(midiParser)
    val songDatabase = ShakuhachiSongDatabase(midiShakuConverter)

    audioCapture = FakeAudioCapture()
    tonePlayer = FakeTonePlayer()
    viewModel =
      HeroViewModel(
        audioCapture,
        GoertzelNoteDetector(),
        InMemoryAppPreferences(),
        songDatabase,
        audioFileReader = FakeAudioFileReader(),
        savedSongStorage = InMemorySavedSongStorage(),
        songShareService = InMemorySongShareService(),
        tonePlayer = tonePlayer,
      )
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
  fun bpmIsBoundedToSupportedTempoRange() {
    viewModel.setBpm(0)
    assertEquals(40, viewModel.uiState.value.bpm)

    viewModel.setBpm(240)
    assertEquals(120, viewModel.uiState.value.bpm)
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
