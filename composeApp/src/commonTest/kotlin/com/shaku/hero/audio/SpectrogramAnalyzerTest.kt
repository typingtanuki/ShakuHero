package com.shaku.hero.audio

import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SpectrogramAnalyzerTest {
  @Test
  fun emptyInputHasNoFrames() {
    val result = SpectrogramAnalyzer.analyze(FloatArray(0), 44_100)

    assertEquals(0, result.frameCount)
    assertEquals(128, result.frequencyBandCount)
    assertEquals(0, result.magnitudes.size)
    assertEquals(4096, result.fftSize)
    assertEquals(2048, result.hopSizeSamples)
  }

  @Test
  fun silenceMapsToZero() {
    val result = SpectrogramAnalyzer.analyze(FloatArray(5000), 44_100)

    assertEquals(3, result.frameCount)
    assertEquals(result.frameCount * result.frequencyBandCount, result.magnitudes.size)
    assertTrue(result.magnitudes.all { (it.toInt() and 0xff) == 0 })
  }

  @Test
  fun knownTonePeaksInItsLogFrequencyBand() {
    val sampleRate = 44_100
    val toneHz = 1_000.0
    val samples =
      FloatArray(4096) { index ->
        (0.7 * sin(2.0 * PI * toneHz * index / sampleRate)).toFloat()
      }

    val progress = mutableListOf<Float>()
    val result =
      SpectrogramAnalyzer.analyze(
        samples,
        sampleRate,
        onProgress = { value -> progress.add(value) },
      )
    val firstFrame = result.magnitudes.copyOfRange(0, result.frequencyBandCount)
    val peakBand = firstFrame.indices.maxByOrNull { firstFrame[it].toInt() and 0xff }!!
    val expectedBand =
      (kotlin.math.ln(toneHz / 80.0) / kotlin.math.ln(8_000.0 / 80.0) * result.frequencyBandCount).toInt()

    assertEquals(2, result.frameCount)
    assertEquals(listOf(0.5f, 1f), progress)
    assertEquals(result.frameCount * result.frequencyBandCount, result.magnitudes.size)
    assertTrue(kotlin.math.abs(peakBand - expectedBand) <= 1, "peak band $peakBand should be near $expectedBand")
    assertTrue((firstFrame[peakBand].toInt() and 0xff) > 0)
  }
}
