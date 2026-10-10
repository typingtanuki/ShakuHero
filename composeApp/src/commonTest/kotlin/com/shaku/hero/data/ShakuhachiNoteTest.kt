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
  fun testEnglishLabels() {
    assertEquals("Ro", ShakuhachiNoteNotationConverter.getLabel(ShakuhachiNote.RO, NoteGlyphSet.KINKO_ROMAJI))
    assertEquals("RoM", ShakuhachiNoteNotationConverter.getLabel(ShakuhachiNote.RO_M, NoteGlyphSet.KINKO_ROMAJI))
    assertEquals("Ts", ShakuhachiNoteNotationConverter.getLabel(ShakuhachiNote.TSU, NoteGlyphSet.KINKO_ROMAJI))
    assertEquals("TsM", ShakuhachiNoteNotationConverter.getLabel(ShakuhachiNote.TSU_M, NoteGlyphSet.KINKO_ROMAJI))
    assertEquals("TsD", ShakuhachiNoteNotationConverter.getLabel(ShakuhachiNote.TSU_DM, NoteGlyphSet.KINKO_ROMAJI))
  }
}
