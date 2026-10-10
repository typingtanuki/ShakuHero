package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertEquals

class ShakuhachiPitchDatabaseTest {
  @Test
  fun testPitchesFor1_9Otsu() {
    val length = ShakuhachiLength.L_1_9
    val register = ShakuhachiRegister.OTSU
    val pitches = ShakuhachiPitchDatabase.getPitches(length, register)

    val expectedPitches =
      mapOf(
        ShakuhachiNote.RO to "C#4",
        ShakuhachiNote.TSU to "E4",
        ShakuhachiNote.RE to "F#4",
        ShakuhachiNote.CHI to "G#4",
        ShakuhachiNote.RI to "B4",
        ShakuhachiNote.HI to "C#5",
      )

    for ((note, expectedWestern) in expectedPitches) {
      val pitch = pitches.find { it.note == note }
      assertEquals(
        expectedWestern,
        pitch?.westernNote,
        "Expected $note to be $expectedWestern for 1.9 Otsu",
      )
    }
  }

  @Test
  fun tsuMeriUsesKinkoReferenceBelowEqualTemperedEb() {
    val pitch =
      ShakuhachiPitchDatabase
        .getPitches(ShakuhachiLength.L_1_8, ShakuhachiRegister.OTSU)
        .single { it.note == ShakuhachiNote.TSU_M }
    val equalTemperedEb = NoteFrequencyConverter.noteToFrequency("Eb4")

    assertEquals("D#4", pitch.westernNote)
    assertEquals(-125, ShakuhachiNote.TSU_M.pitchOffsetCents())
    kotlin.test.assertTrue(pitch.frequency < equalTemperedEb)
  }

  @Test
  fun testPitchesFor1_9Kan() {
    val length = ShakuhachiLength.L_1_9
    val register = ShakuhachiRegister.KAN
    val pitches = ShakuhachiPitchDatabase.getPitches(length, register)

    val expectedPitches =
      mapOf(
        ShakuhachiNote.RO to "C#5",
        ShakuhachiNote.TSU to "E5",
        ShakuhachiNote.RE to "F#5",
        ShakuhachiNote.CHI to "G#5",
        ShakuhachiNote.RI to "B5",
        ShakuhachiNote.HI to "C#6",
      )

    for ((note, expectedWestern) in expectedPitches) {
      val pitch = pitches.find { it.note == note }
      assertEquals(
        expectedWestern,
        pitch?.westernNote,
        "Expected $note to be $expectedWestern for 1.9 Kan",
      )
    }
  }
}
