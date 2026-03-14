package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertEquals

class ShakuhachiRegisterTest {
  @Test
  fun testRegisterLabels() {
    assertEquals("乙", ShakuhachiRegister.OTSU.label)
    assertEquals("Ot", ShakuhachiRegister.OTSU.englishLabel)
    
    assertEquals("甲", ShakuhachiRegister.KAN.label)
    assertEquals("Ka", ShakuhachiRegister.KAN.englishLabel)
    
    assertEquals("大甲", ShakuhachiRegister.DAI_KAN.label)
    assertEquals("DK", ShakuhachiRegister.DAI_KAN.englishLabel)
  }
}
