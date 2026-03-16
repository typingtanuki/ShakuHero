package com.shaku.hero.viewmodel

import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.SimplePitchDetector
import com.shaku.hero.data.AppLanguage
import com.shaku.hero.data.AppPreferences
import com.shaku.hero.data.CardStyle
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiResourceReader
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.NotationStyle
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSongDatabase
import kotlinx.coroutines.flow.Flow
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

class FakePreferences : AppPreferences {
  override val notationStyle: Flow<NotationStyle> = MutableStateFlow(NotationStyle.KINKO)
  override val language: Flow<AppLanguage> = MutableStateFlow(AppLanguage.JAPANESE)
  override val shakuhachiLength: Flow<ShakuhachiLength> = MutableStateFlow(ShakuhachiLength.L_2_1)
  override val shakuhachiRegister: Flow<ShakuhachiRegister> =
    MutableStateFlow(ShakuhachiRegister.KAN)

  override suspend fun setNotationStyle(style: NotationStyle) {}

  override suspend fun setLanguage(language: AppLanguage) {}

  override suspend fun setShakuhachiLength(length: ShakuhachiLength) {}

  override suspend fun setShakuhachiRegister(register: ShakuhachiRegister) {}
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
        SimplePitchDetector(),
        FakePreferences(),
        songDatabase,
      )
  }

  @Test
  fun testCardStyleSetting() {
    assertEquals(CardStyle.KANA, viewModel.uiState.value.cardStyle)

    viewModel.setCardStyle(CardStyle.ENGLISH)
    assertEquals(CardStyle.ENGLISH, viewModel.uiState.value.cardStyle)

    viewModel.setCardStyle(CardStyle.NUMBER)
    assertEquals(CardStyle.NUMBER, viewModel.uiState.value.cardStyle)
  }
}
