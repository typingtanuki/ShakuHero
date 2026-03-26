package com.shaku.hero.data

import com.shaku.hero.data.notation.RegisterGlyphSet
import com.shaku.hero.data.notation.ShakuhachiRegisterNotationConverter
import kotlin.test.Test
import kotlin.test.assertEquals

class ShakuhachiRegisterTest {
  @Test
  fun testRegisterLabels() {
    assertEquals("乙", ShakuhachiRegisterNotationConverter.getLabel(ShakuhachiRegister.OTSU, RegisterGlyphSet.KANJI))
    assertEquals("Ot", ShakuhachiRegisterNotationConverter.getLabel(ShakuhachiRegister.OTSU, RegisterGlyphSet.ROMAJI))

    assertEquals("甲", ShakuhachiRegisterNotationConverter.getLabel(ShakuhachiRegister.KAN, RegisterGlyphSet.KANJI))
    assertEquals("Ka", ShakuhachiRegisterNotationConverter.getLabel(ShakuhachiRegister.KAN, RegisterGlyphSet.ROMAJI))

    assertEquals(
      "大甲",
      ShakuhachiRegisterNotationConverter.getLabel(ShakuhachiRegister.DAI_KAN, RegisterGlyphSet.KANJI),
    )
    assertEquals(
      "DK",
      ShakuhachiRegisterNotationConverter.getLabel(ShakuhachiRegister.DAI_KAN, RegisterGlyphSet.ROMAJI),
    )
  }
}
