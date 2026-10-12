package com.shaku.hero.audio

import kotlin.test.Test
import kotlin.test.assertTrue

class ShakuhachiSoundModelTest {
  @Test
  fun generatedSamplesStayBoundedAndFingeringChangesTheSpectrum() {
    val closedFingering = ShakuhachiSoundModel(44_100f)
    val openFingering = ShakuhachiSoundModel(44_100f)
    var fingeringDifference = 0f
    var previousSample = 0f

    repeat(8_000) {
      val closedSample = closedFingering.nextSample(220f, 0.8f, 0f)
      val openSample = openFingering.nextSample(220f, 0.8f, 1f)
      assertTrue(closedSample.isFinite() && closedSample in -1f..1f)
      fingeringDifference += kotlin.math.abs(closedSample - openSample)
      previousSample = closedSample
    }

    val transitionedSample = closedFingering.nextSample(330f, 0.8f, 0.5f)
    assertTrue(kotlin.math.abs(transitionedSample - previousSample) < 0.1f)
    assertTrue(fingeringDifference > 1f, "Fingering openness should alter harmonic balance")
  }
}
