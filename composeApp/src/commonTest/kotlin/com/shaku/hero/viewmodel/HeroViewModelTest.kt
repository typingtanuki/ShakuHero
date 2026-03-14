package com.shaku.hero.viewmodel

import com.shaku.hero.audio.AudioCapture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.MutableStateFlow

class FakeAudioCapture : AudioCapture {
    override val captureState = MutableStateFlow(AudioCapture.CaptureState.IDLE)
    override val audioSamples = MutableStateFlow(AudioCapture.AudioSample(FloatArray(0), 44100, 0L))
    override suspend fun startCapture(sampleRate: Int, bufferSize: Int) = true
    override suspend fun stopCapture() {}
    override suspend fun hasMicrophonePermission() = true
    override suspend fun requestMicrophonePermission() = true
    override fun release() {}
}

class HeroViewModelTest {
    @Test
    fun testCardStyleSetting() {
        val viewModel = HeroViewModel(FakeAudioCapture())
        assertEquals(CardStyle.KANA, viewModel.uiState.value.cardStyle)
        
        viewModel.setCardStyle(CardStyle.ENGLISH)
        assertEquals(CardStyle.ENGLISH, viewModel.uiState.value.cardStyle)
        
        viewModel.setCardStyle(CardStyle.NUMBER)
        assertEquals(CardStyle.NUMBER, viewModel.uiState.value.cardStyle)
    }
}
