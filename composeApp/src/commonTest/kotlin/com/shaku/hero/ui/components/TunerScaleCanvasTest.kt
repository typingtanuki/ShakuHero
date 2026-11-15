package com.shaku.hero.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals

class TunerScaleCanvasTest {
  @Test
  fun outOfScalePitchesPinToTheCorrespondingScaleEdge() {
    assertEquals(180f, tunerPitchMarkerY(39.0, 40.0, 80.0, 38.0, 44.0, 200f, 20f))
    assertEquals(20f, tunerPitchMarkerY(81.0, 40.0, 80.0, 38.0, 44.0, 200f, 20f))
  }

  @Test
  fun inScalePitchUsesItsRelativePosition() {
    assertEquals(100f, tunerPitchMarkerY(60.0, 40.0, 80.0, 38.0, 44.0, 200f, 20f), 0.001f)
  }
}
