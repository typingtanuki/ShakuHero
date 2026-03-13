package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertEquals

class SongNotationParserTest {
  @Test
  fun testParseBasicNotes() {
    val notation = "ロ乙ツ甲レ大甲"
    val notes = SongNotationParser.parseNotation(notation)

    assertEquals(3, notes.size)
    assertEquals(ShakuhachiNote.RO, notes[0].note)
    assertEquals(ShakuhachiRegister.OTSU, notes[0].register)
    assertEquals(ShakuhachiNote.TSU, notes[1].note)
    assertEquals(ShakuhachiRegister.KAN, notes[1].register)
    assertEquals(ShakuhachiNote.RE, notes[2].note)
    assertEquals(ShakuhachiRegister.DAI_KAN, notes[2].register)
  }

  @Test
  fun testParseMeriNotes() {
    val notation = "ロメ乙ツ大メ甲"
    val notes = SongNotationParser.parseNotation(notation)

    assertEquals(2, notes.size)
    assertEquals(ShakuhachiNote.RO_M, notes[0].note)
    assertEquals(ShakuhachiRegister.OTSU, notes[0].register)
    assertEquals(ShakuhachiNote.TSU_DM, notes[1].note)
    assertEquals(ShakuhachiRegister.KAN, notes[1].register)
  }

  @Test
  fun testParseParameters() {
    val notation = "ロ乙(8,4,0.5,1.0,0.3)"
    val notes = SongNotationParser.parseNotation(notation)

    assertEquals(1, notes.size)
    val note = notes[0]
    assertEquals(ShakuhachiNote.RO, note.note)
    assertEquals(8, note.noteDuration)
    assertEquals(4, note.pauseDuration)
    assertEquals(0.5f, note.vibrato)
    assertEquals(1.0f, note.attackStrength)
    assertEquals(0.3f, note.releaseStrength)
  }

  @Test
  fun testToNotationString() {
    // Only show params if they differ from defaults: (4,0,0.0,1.0,0.5)
    val notation = "ロ乙ツ甲(8,0,0,1,0.5)リ大メ大甲(4,2,0.1,0.8,0.4)"
    val notes = SongNotationParser.parseNotation(notation)
    val result = SongNotationParser.toNotationString(notes)

    assertEquals(notation, result)
  }

  @Test
  fun testUnknownCharacters() {
    val notation = "ロXツ"
    try {
      SongNotationParser.parseNotation(notation)
      assert(false)
    } catch (e: IllegalArgumentException) {
      assertEquals("Invalid note symbol at index 1: 'X'", e.message)
    }
  }

  @Test
  fun testRoundTrip() {
    // Note: ロ乙(4,0,0.0,1.0,0.5) is default, so it's omitted in string generation
    val original = "ロ乙ツメ甲(2,1,0.2,1,0.6)リ大メ大甲(8,4,0,1,0.5)"
    val notes = SongNotationParser.parseNotation(original)
    val generated = SongNotationParser.toNotationString(notes)
    val notes2 = SongNotationParser.parseNotation(generated)

    assertEquals(original, generated)
    assertEquals(notes, notes2)
  }
}
