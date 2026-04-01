package com.shaku.hero.viewmodel

import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.GoertzelNoteDetector
import com.shaku.hero.data.AudioFileReader
import com.shaku.hero.data.AudioStreamInfo
import com.shaku.hero.data.InMemoryAppPreferences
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
  override val captureState = MutableStateFlow(AudioCapture.CaptureState.IDLE)
  override val audioSamples = MutableStateFlow(AudioCapture.AudioSample(FloatArray(0), 44100, 0L))

  override suspend fun startCapture(
    sampleRate: Int,
    bufferSize: Int,
  ) = true

  override suspend fun stopCapture() {}

  override suspend fun hasMicrophonePermission() = true

  override suspend fun requestMicrophonePermission() = true

  override fun release() {}
}

class FakeAudioFileReader : AudioFileReader {
  override fun streamAudioFile(
    path: String,
    onInfo: (AudioStreamInfo) -> Unit,
    onSamples: (FloatArray) -> Unit,
  ) {
    TODO("Not yet implemented")
  }
}

class HeroViewModelTest {
  private lateinit var viewModel: HeroViewModel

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

    viewModel =
      HeroViewModel(
        FakeAudioCapture(),
        GoertzelNoteDetector(),
        InMemoryAppPreferences(),
        songDatabase,
        audioFileReader = FakeAudioFileReader(),
      )
  }

  @Test
  fun testNotationSetting() {
    assertEquals(TimingNotation.KINKO_DOTS, viewModel.uiState.value.notation.timingNotation)
    assertEquals(NoteGlyphSet.KINKO_KANA, viewModel.uiState.value.notation.noteGlyphSet)
    assertEquals(RegisterGlyphSet.KANJI, viewModel.uiState.value.notation.registerGlyphSet)
    assertEquals(CardSize.SEMI_PROPORTIONAL, viewModel.uiState.value.notation.cardSize)
  }
}
