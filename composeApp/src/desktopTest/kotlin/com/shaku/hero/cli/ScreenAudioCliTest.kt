package com.shaku.hero.cli

import kotlin.test.Test
import kotlin.test.assertEquals

class ScreenAudioCliTest {
  @Test
  fun classifierModelRequiresExplicitShakuhachiAssumption() {
    val result = ScreenAudioCli.run(arrayOf("--classifier-model", "model.json", "recording.wav"))

    assertEquals(2, result)
  }

  @Test
  fun shakuhachiAssumptionRequiresClassifierModel() {
    val result = ScreenAudioCli.run(arrayOf("--assume-shakuhachi-present", "recording.wav"))

    assertEquals(2, result)
  }
}
