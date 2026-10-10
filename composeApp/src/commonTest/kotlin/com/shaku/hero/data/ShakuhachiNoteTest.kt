package com.shaku.hero.data

import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.notation.ShakuhachiNoteNotationConverter
import kotlin.test.Test
import kotlin.test.assertEquals

class ShakuhachiNoteTest {
  @Test
  fun testHoleCounts() {
    assertEquals(0, ShakuhachiNote.RO.holeCount)
    assertEquals(0, ShakuhachiNote.RO_M.holeCount)
    assertEquals(1, ShakuhachiNote.TSU.holeCount)
    assertEquals(2, ShakuhachiNote.RE.holeCount)
    assertEquals(3, ShakuhachiNote.CHI.holeCount)
    assertEquals(4, ShakuhachiNote.RI.holeCount)
    assertEquals(5, ShakuhachiNote.HI.holeCount)
  }

  @Test
  fun kinkoHiIsTheAppHighEndpointNotTheAlternateHaVariant() {
    assertEquals(12, ShakuhachiNote.HI.intervalFromRo)
    assertEquals("ヒ", ShakuhachiNoteNotationConverter.getNoteGlyph(ShakuhachiNote.HI, NoteGlyphSet.KINKO_KANA))
    assertEquals("ヒメ", ShakuhachiNoteNotationConverter.getLabel(ShakuhachiNote.HI_M, NoteGlyphSet.KINKO_KANA))
  }

  @Test
  fun tozanGlyphsUseHaForTheRiPitchIdentityWithoutChangingKinko() {
    val expected =
      listOf(
        ShakuhachiNote.RO to "ロ",
        ShakuhachiNote.TSU to "ツ",
        ShakuhachiNote.RE to "レ",
        ShakuhachiNote.CHI to "チ",
        ShakuhachiNote.RI to "ハ",
      )

    val patterns = ShakuhachiNoteNotationConverter.getPatterns(NoteGlyphSet.TOZAN_KANA)
    expected.forEach { mapping ->
      val label = ShakuhachiNoteNotationConverter.getLabel(mapping.first, NoteGlyphSet.TOZAN_KANA)
      val pattern = patterns.single { it.pattern == mapping.second }
      assertEquals(mapping.second, label)
      assertEquals(mapping.first, pattern.note)
    }
    assertEquals("リ", ShakuhachiNoteNotationConverter.getLabel(ShakuhachiNote.RI, NoteGlyphSet.KINKO_KANA))
    assertEquals("ハメ", ShakuhachiNoteNotationConverter.getLabel(ShakuhachiNote.RI_M, NoteGlyphSet.TOZAN_KANA))
  }

  @Test
  fun testEnglishLabels() {
    assertEquals("Ro", ShakuhachiNoteNotationConverter.getLabel(ShakuhachiNote.RO, NoteGlyphSet.KINKO_ROMAJI))
    assertEquals("RoM", ShakuhachiNoteNotationConverter.getLabel(ShakuhachiNote.RO_M, NoteGlyphSet.KINKO_ROMAJI))
    assertEquals("Ts", ShakuhachiNoteNotationConverter.getLabel(ShakuhachiNote.TSU, NoteGlyphSet.KINKO_ROMAJI))
    assertEquals("TsM", ShakuhachiNoteNotationConverter.getLabel(ShakuhachiNote.TSU_M, NoteGlyphSet.KINKO_ROMAJI))
    assertEquals("TsD", ShakuhachiNoteNotationConverter.getLabel(ShakuhachiNote.TSU_DM, NoteGlyphSet.KINKO_ROMAJI))
  }
}
