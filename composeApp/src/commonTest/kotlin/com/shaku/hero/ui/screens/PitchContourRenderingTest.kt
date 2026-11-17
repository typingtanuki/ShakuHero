package com.shaku.hero.ui.screens

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PitchContourRenderingTest {
  @Test
  fun mapsLogarithmicSpectrogramFrequencyLimitsToCanvasEdges() {
    assertEquals(1f, pitchContourYFraction(80f, 48_000))
    assertEquals(0f, pitchContourYFraction(8_000f, 48_000))
    assertNull(pitchContourYFraction(2_500f, 4_000))
  }
}
