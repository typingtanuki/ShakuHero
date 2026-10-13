package com.shaku.hero.data

import kotlin.math.pow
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
  fun tsuMeriUsesLengthRelativeSemitoneInterval() {
    val pitch =
      ShakuhachiPitchDatabase
        .getPitches(ShakuhachiLength.L_1_8, ShakuhachiRegister.OTSU)
        .single { it.note == ShakuhachiNote.TSU_M }
    assertEquals("E4", pitch.westernNote)
    kotlin.test.assertEquals(NoteFrequencyConverter.noteToFrequency("E4"), pitch.frequency, 0.02f)
  }

  @Test
  fun meriVariantsUseSemitoneAndWholeToneIntervals() {
    val pitches = ShakuhachiPitchDatabase.getPitches(ShakuhachiLength.L_1_8, ShakuhachiRegister.OTSU)
    val tsu = pitches.single { it.note == ShakuhachiNote.TSU }.frequency
    val tsuMeri = pitches.single { it.note == ShakuhachiNote.TSU_M }.frequency
    val tsuDaiMeri = pitches.single { it.note == ShakuhachiNote.TSU_DM }.frequency

    assertEquals(tsu / 2.0.pow(1.0 / 12.0).toFloat(), tsuMeri, 1f)
    assertEquals(tsu / 2.0.pow(2.0 / 12.0).toFloat(), tsuDaiMeri, 1f)

    val registeredPitches = ShakuhachiPitchDatabase.getPitchesWithRegister(ShakuhachiLength.L_1_8)
    val registeredTsu = registeredPitches.single { it.note == ShakuhachiNote.TSU && it.register == ShakuhachiRegister.OTSU }
    val registeredTsuMeri = registeredPitches.single { it.note == ShakuhachiNote.TSU_M && it.register == ShakuhachiRegister.OTSU }

    assertEquals(registeredTsu.frequency / 2.0.pow(1.0 / 12.0).toFloat(), registeredTsuMeri.frequency, 1f)
  }

  @Test
  fun closestPitchPrefersLowerNoteWhenRegistersShareAPitch() {
    val expected =
      ShakuhachiPitchDatabase
        .getPitchesWithRegister(ShakuhachiLength.L_1_8)
        .single { it.note == ShakuhachiNote.RO_M && it.register == ShakuhachiRegister.KAN }

    val actual = ShakuhachiPitchDatabase.findClosestPitchWithRegister(expected.frequency, ShakuhachiLength.L_1_8)

    assertEquals(ShakuhachiNote.RO_M, actual?.pitch?.note)
    assertEquals(ShakuhachiRegister.KAN, actual?.pitch?.register)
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
