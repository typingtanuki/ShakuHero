package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertEquals

class KinkoExerciseRegressionTest {
  @Test
  fun beginnerExerciseParsesCoreKinkoNotesInOrder() {
    val notes = SongNotationParser.parseNotation("ロツレチリ").second

    assertEquals(
      listOf(ShakuhachiNote.RO, ShakuhachiNote.TSU, ShakuhachiNote.RE, ShakuhachiNote.CHI, ShakuhachiNote.RI),
      notes.map { it.note },
    )
  }

  @Test
  fun explicitOctaveChangesCarryForwardUntilAnotherMark() {
    val notes = SongNotationParser.parseNotation("乙リ甲ロツレ乙チ").second

    assertEquals(
      listOf(
        ShakuhachiRegister.OTSU,
        ShakuhachiRegister.KAN,
        ShakuhachiRegister.KAN,
        ShakuhachiRegister.KAN,
        ShakuhachiRegister.OTSU,
      ),
      notes.map { it.register },
    )
  }

  @Test
  fun repeatedNoteExerciseRetainsRepeatedEventsWithoutAddingAnInterveningNote() {
    val notes = SongNotationParser.parseNotation("リリロ").second

    assertEquals(listOf(ShakuhachiNote.RI, ShakuhachiNote.RI, ShakuhachiNote.RO), notes.map { it.note })
  }

  @Test
  fun beginnerRhythmDurationsUseAppSixteenthUnits() {
    val notes = SongNotationParser.parseNotation("レチ|リ||").second

    assertEquals(listOf(4, 2, 1), notes.map { it.noteDuration })
  }
}
