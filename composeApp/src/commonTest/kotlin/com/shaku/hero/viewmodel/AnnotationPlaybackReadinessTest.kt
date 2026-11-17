package com.shaku.hero.viewmodel

import com.shaku.hero.audio.AnnotationAudioPlayer
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.data.AudioFileReader
import com.shaku.hero.data.AudioStreamInfo
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiResourceReader
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.ShakuhachiSongDatabase
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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

  private fun createViewModel(audioPlayer: FakeAnnotationAudioPlayer): AnnotationViewModel {
    val resourceReader =
      object : MidiResourceReader {
        override fun getMidiFilesFromResources(): List<String> = emptyList()

        override fun readFileAsBytes(filePath: String): ByteArray =
          if (filePath == "bundled-songs.json" || filePath == "imported-notation-index.json") "[]".encodeToByteArray() else ByteArray(0)
      }
    val songDatabase = ShakuhachiSongDatabase(MidiShakuConverter(MidiParser(resourceReader)))
    return AnnotationViewModel(songDatabase, audioPlayer, SilentAudioFileReader(), NoOpTonePlayer())
  }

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

  override fun prepare(
    recordingName: String,
    onPrepared: (durationMs: Long) -> Unit,
    onCompleted: () -> Unit,
    onFailure: (String) -> Unit,
  ) {
    this.onPrepared = onPrepared
  }

  fun completePreparation() {
    checkNotNull(onPrepared) { "Player preparation was not requested" }(1_000L)
  }

  override fun play() {
    playCount++
  }

  override fun pause() = Unit

  override fun seekTo(positionMs: Long) = Unit

  override fun currentPositionMs(): Long = 0L

  override fun stop() = Unit
}

private class SilentAudioFileReader : AudioFileReader {
  override fun streamAudioFile(
    path: String,
    onInfo: (AudioStreamInfo) -> Unit,
    onSamples: (FloatArray) -> Unit,
  ) {
    onInfo(AudioStreamInfo(sampleRate = 16_000, channels = 1, durationMs = 1_000L))
    onSamples(FloatArray(16_000))
  }
}

private class NoOpTonePlayer : TonePlayer {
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

  override fun stopTone() = Unit
}
