package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SongNotationParserTest {
  @Test
  fun testParseBasicNotes() {
    val notation = "乙ロ甲ツ大甲レ"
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
  fun testParseDurationSuffixes() {
    val notation = "リ||チ|レリ-ツ--ロ---リ~~~"
    val notes = SongNotationParser.parseNotation(notation)

    assertEquals(7, notes.size)

    // リ|| -> 16th (duration 1)
    assertEquals(ShakuhachiNote.RI, notes[0].note)
    assertEquals(1, notes[0].noteDuration)

    // チ| -> 8th (duration 2)
    assertEquals(ShakuhachiNote.CHI, notes[1].note)
    assertEquals(2, notes[1].noteDuration)

    // レ -> 4th (duration 4)
    assertEquals(ShakuhachiNote.RE, notes[2].note)
    assertEquals(4, notes[2].noteDuration)

    // リ- -> 1/2 (duration 8)
    assertEquals(ShakuhachiNote.RI, notes[3].note)
    assertEquals(8, notes[3].noteDuration)

    // ツ-- -> 3/4 (duration 12)
    assertEquals(ShakuhachiNote.TSU, notes[4].note)
    assertEquals(12, notes[4].noteDuration)

    // ロ--- -> full (duration 16)
    assertEquals(ShakuhachiNote.RO, notes[5].note)
    assertEquals(16, notes[5].noteDuration)

    // リ~~~ -> full with tremolo (duration 16)
    assertEquals(ShakuhachiNote.RI, notes[6].note)
    assertEquals(16, notes[6].noteDuration)
    assertEquals(1.0f, notes[6].tremolo)
  }

  @Test
  fun testParseRestWithSuffixes() {
    val notation = "ロ 0| ツ 0|| レ 0- チ 0~~~"
    val notes = SongNotationParser.parseNotation(notation)

    assertEquals(8, notes.size)

    // 0| -> 8th rest
    val rest1 = notes[1]
    assertEquals(ShakuhachiNote.REST, rest1.note)
    assertEquals(2, rest1.noteDuration)

    // 0|| -> 16th rest
    val rest2 = notes[3]
    assertEquals(ShakuhachiNote.REST, rest2.note)
    assertEquals(1, rest2.noteDuration)

    // 0- -> 1/2 rest
    val rest3 = notes[5]
    assertEquals(ShakuhachiNote.REST, rest3.note)
    assertEquals(8, rest3.noteDuration)

    // 0~~~ -> full rest with tremolo (stored as 1.0f)
    val rest4 = notes[7]
    assertEquals(ShakuhachiNote.REST, rest4.note)
    assertEquals(16, rest4.noteDuration)
    assertEquals(1.0f, rest4.tremolo)
  }

  @Test
  fun testRegisterPrefixAndSuffix() {
    val notation = "甲ツ レ 乙ロ"
    val notes = SongNotationParser.parseNotation(notation)

    assertEquals(3, notes.size)
    assertEquals(ShakuhachiRegister.KAN, notes[0].register)
    assertEquals(ShakuhachiNote.TSU, notes[0].note)

    assertEquals(ShakuhachiRegister.KAN, notes[1].register)
    assertEquals(ShakuhachiNote.RE, notes[1].note)

    assertEquals(ShakuhachiRegister.OTSU, notes[2].register)
    assertEquals(ShakuhachiNote.RO, notes[2].note)
  }

  @Test
  fun testToNotationStringWithRestSuffixes() {
    val notation = "ロ0|ツ0||レ0-チ0~~~"
    val notes = SongNotationParser.parseNotation(notation)
    val result = SongNotationParser.toNotationString(notes)

    // Explicit register markers added by toNotationString
    val expected = "乙ロ0|ツ0||レ0-チ0~~~"
    assertEquals(expected, result)
  }

  @Test
  fun testParseParameters() {
    val notation = "乙ロ(8,4,0.5,1.0,0.3)"
    val notes = SongNotationParser.parseNotation(notation)

    assertEquals(2, notes.size)
    val note = notes[0]
    assertEquals(ShakuhachiNote.RO, note.note)
    assertEquals(8, note.noteDuration)
    assertEquals(0.5f, note.vibrato)
    assertEquals(1.0f, note.attackStrength)
    assertEquals(0.3f, note.releaseStrength)

    val rest = notes[1]
    assertEquals(ShakuhachiNote.REST, rest.note)
    assertEquals(4, rest.noteDuration)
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
  fun testComplexSong() {
    val notation =
      "リ||チ~~~0|レ||リ||レ~~~0|ロ||レ||ロ~~~" +
        "甲ツメロ|乙リ|チ|レ|チ|0チ|リ|チ|レ|ツメレチ-"
    val notes = SongNotationParser.parseNotation(notation)

    assertEquals(24, notes.size)
    checkNote(notes[0], ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 1)
    checkNote(notes[1], ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 16)
    checkNote(notes[2], ShakuhachiNote.REST, ShakuhachiRegister.OTSU, 2)
    checkNote(notes[3], ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 1)
    checkNote(notes[4], ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 1)
    checkNote(notes[5], ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 16)
    checkNote(notes[6], ShakuhachiNote.REST, ShakuhachiRegister.OTSU, 2)
    checkNote(notes[7], ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 1)
    checkNote(notes[8], ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 1)
    checkNote(notes[9], ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 16)
    checkNote(notes[10], ShakuhachiNote.TSU_M, ShakuhachiRegister.KAN, 4)
    checkNote(notes[11], ShakuhachiNote.RO, ShakuhachiRegister.KAN, 2)
    checkNote(notes[12], ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 2)
    checkNote(notes[13], ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2)
    checkNote(notes[14], ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 2)
  }

  @Test
  fun testRoundTrip() {
    val original = "乙ロ甲ツメ(2,1,0.2,1,0.6)大甲リ大メ-リ~~~0|0-0~~~"
    val notes = SongNotationParser.parseNotation(original)

    checkNote(notes[0], ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 4)
    checkNote(notes[1], ShakuhachiNote.TSU_M, ShakuhachiRegister.KAN, 2)
    checkNote(notes[2], ShakuhachiNote.REST, ShakuhachiRegister.KAN, 1)

    val generated = SongNotationParser.toNotationString(notes)
    // Note: toNotationString might not produce EXACT same string if it simplifies things
    // but notes should be same.

    val notes2 = SongNotationParser.parseNotation(generated)
    assertEquals(notes.size, notes2.size)
    for (i in notes.indices) {
      assertEquals(notes[i].note, notes2[i].note)
      assertEquals(notes[i].noteDuration, notes2[i].noteDuration)
      assertEquals(notes[i].register, notes2[i].register)
    }
  }

  @Test
  fun testUnmatchedOpeningBracketThrows() {
    assertFailsWith<IllegalArgumentException> {
      SongNotationParser.parseNotation("ロ(")
    }
  }

  @Test
  fun testUnmatchedClosingBracketThrows() {
    assertFailsWith<IllegalArgumentException> {
      SongNotationParser.parseNotation("ロ)")
    }
  }

  @Test
  fun testFallbackNotationForIrregularDuration() {
    val notes =
      listOf(
        ShakuhachiNoteWithRegister(
          note = ShakuhachiNote.RO,
          register = ShakuhachiRegister.OTSU,
          noteDuration = 3,
          vibrato = 0.2f,
        ),
      )

    val result = SongNotationParser.toNotationString(notes)
    assertEquals("乙ロ(3,0.2,1,0.5)", result)
  }
}

fun checkNote(
  found: ShakuhachiNoteWithRegister,
  note: ShakuhachiNote,
  register: ShakuhachiRegister,
  noteDuration: Int,
) {
  assertEquals(note, found.note)
  assertEquals(register, found.register)
  assertEquals(noteDuration, found.noteDuration)
}
