package com.shaku.hero.data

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
  fun testEnglishLabels() {
    assertEquals("Ro", ShakuhachiNote.RO.englishLabel)
    assertEquals("rm", ShakuhachiNote.RO_M.englishLabel)
    assertEquals("Ts", ShakuhachiNote.TSU.englishLabel)
    assertEquals("tm", ShakuhachiNote.TSU_M.englishLabel)
    assertEquals("td", ShakuhachiNote.TSU_DM.englishLabel)
  }
}
