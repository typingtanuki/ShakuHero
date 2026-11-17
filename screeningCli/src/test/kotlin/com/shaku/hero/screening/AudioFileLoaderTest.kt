package com.shaku.hero.screening

import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AudioFileLoaderTest {
  @Test
  fun resamplingPreservesDurationAndSuppressesFrequenciesAboveTargetNyquist() {
    val wantedTone =
      FloatArray(44_100) { index ->
        (0.3 * sin(2.0 * PI * 440.0 * index / 44_100.0)).toFloat()
      }
    val aliasTone =
      FloatArray(48_000) { index ->
        (0.5 * sin(2.0 * PI * 12_000.0 * index / 48_000.0)).toFloat()
      }

    val resampledWantedTone = resampleTo16k(wantedTone, 44_100)
    val resampledAliasTone = resampleTo16k(aliasTone, 48_000)
    var aliasPower = 0.0
    for (sample in resampledAliasTone) {
      val value = sample.toDouble()
      aliasPower += value * value
    }
    val aliasRms = kotlin.math.sqrt(aliasPower / resampledAliasTone.size).toFloat()

    assertEquals(16_000, resampledWantedTone.size)
    assertEquals(16_000, resampledAliasTone.size)
    assertTrue(resampledWantedTone.maxOf { kotlin.math.abs(it) } > 0.2f)
    assertTrue(
      aliasRms < 0.05f,
      "High-frequency content aliased into the 16 kHz signal: $aliasRms RMS",
    )
  }
}
