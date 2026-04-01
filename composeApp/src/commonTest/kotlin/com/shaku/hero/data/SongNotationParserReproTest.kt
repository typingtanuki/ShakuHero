package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertEquals

class SongNotationParserReproTest {
  @Test
  fun testReproBug() {
    val notation = "乙ロ甲ツメ"
    val (songName, notes) = SongNotationParser.parseNotation(notation)

    assertEquals(null, songName)
    assertEquals(2, notes.size)

    // First note should be RO in OTSU register
    assertEquals(ShakuhachiNote.RO, notes[0].note)
    assertEquals(ShakuhachiRegister.OTSU, notes[0].register)

    // Second note should be TSU_M in KAN register
    assertEquals(ShakuhachiNote.TSU_M, notes[1].note)
    assertEquals(ShakuhachiRegister.KAN, notes[1].register)
  }
}
