package com.shaku.hero.audio

import kotlin.test.Test
import kotlin.test.assertEquals

class TakeAndGuideMixTest {
  @Test
  fun mixHasPureGuideAndTakeEndpoints() {
    assertEquals(0.25f, mixTakeAndGuide(0.25f, -0.75f, 0f))
    assertEquals(-0.75f, mixTakeAndGuide(0.25f, -0.75f, 1f))
    assertEquals(-0.25f, mixTakeAndGuide(0.5f, -1f, 0.5f))
    assertEquals(1f, mixTakeAndGuide(1f, 1f, 0.5f))
  }
}
