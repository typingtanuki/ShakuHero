package com.shaku.hero.ui.screens

import com.shaku.hero.audio.SpectrogramData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SpectrogramTimelineAlignmentTest {
  @Test
  fun sourceAndGeneratedFramesUseWindowCentersOnTheSameTimeline() {
    val source = spectrogram(sampleRate = 44_100, frameCount = 300)
    val generated = spectrogram(sampleRate = 22_050, frameCount = 300)

    val sourceFrameOneCenterMs = spectrogramFrameCenterTimeMs(source, 1)
    val generatedFrameZeroCenterMs = spectrogramFrameCenterTimeMs(generated, 0)
    val sourceFrameThreeCenterMs = spectrogramFrameCenterTimeMs(source, 3)

    assertEquals(generatedFrameZeroCenterMs, sourceFrameOneCenterMs, 0.001)
    assertEquals(0, spectrogramFrameIndexAtTimeMs(generated, sourceFrameOneCenterMs))
    assertEquals(1, spectrogramFrameIndexAtTimeMs(generated, sourceFrameThreeCenterMs))
  }

  @Test
  fun generatedFrameMappingIncludesTileOriginAndDoesNotClampPastTheData() {
    val generated = spectrogram(sampleRate = 22_050, frameCount = 300)
    val source = spectrogram(sampleRate = 44_100, frameCount = 1_000)
    val sourceFrameNearTileStart = spectrogramFrameCenterTimeMs(source, 259)

    assertEquals(0, spectrogramFrameIndexAtTimeMs(generated, sourceFrameNearTileStart, originMs = 12_000.0))
    assertNull(
      spectrogramFrameIndexAtTimeMs(
        generated,
        spectrogramFrameCenterTimeMs(generated, generated.frameCount, originMs = 12_000.0),
        originMs = 12_000.0,
      ),
    )
  }

  @Test
  fun comparisonBandsAlignByFrequencyWhenSampleRatesDiffer() {
    val source = spectrogram(sampleRate = 11_025, frameCount = 1)
    val generated = spectrogram(sampleRate = 22_050, frameCount = 1)
    val sameRate = spectrogram(sampleRate = 22_050, frameCount = 1)

    assertEquals(64, comparisonBandIndices(sameRate, generated)[64])
    assertTrue(comparisonBandIndices(source, generated)[64] < 64)
  }

  private fun spectrogram(
    sampleRate: Int,
    frameCount: Int,
  ): SpectrogramData {
    val frequencyBandCount = 128
    return SpectrogramData(
      sampleRate = sampleRate,
      fftSize = 4_096,
      hopSizeSamples = 2_048,
      frequencyBandCount = frequencyBandCount,
      frameCount = frameCount,
      magnitudes = ByteArray(frameCount * frequencyBandCount),
    )
  }
}
