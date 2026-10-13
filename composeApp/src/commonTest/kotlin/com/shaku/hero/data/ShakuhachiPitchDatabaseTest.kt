package com.shaku.hero.data

import com.shaku.hero.data.notation.ToneMapping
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
    assertEquals(0, ShakuhachiNote.TSU_M.pitchOffsetCents())
    kotlin.test.assertEquals(NoteFrequencyConverter.noteToFrequency("E4"), pitch.frequency, 0.02f)
  }

  @Test
  fun toneMappingsApplySchoolSpecificMeris() {
    fun pitch(
      mapping: ToneMapping,
      note: ShakuhachiNote,
    ): Float =
      ShakuhachiPitchDatabase
        .getPitches(ShakuhachiLength.L_1_8, ShakuhachiRegister.OTSU, toneMapping = mapping)
        .single { it.note == note }
        .frequency

    val kinkoTsuMeri = pitch(ToneMapping.KINKO, ShakuhachiNote.TSU_M)
    val chikuhoTsuMeri = pitch(ToneMapping.CHIKUHO, ShakuhachiNote.TSU_M)
    val myoanTsuMeri = pitch(ToneMapping.MYOAN, ShakuhachiNote.TSU_M)
    val tozanTsuMeri = pitch(ToneMapping.TOZAN, ShakuhachiNote.TSU_M)

    assertEquals(
      chikuhoTsuMeri,
      kinkoTsuMeri,
      0.02f,
    )
    assertEquals(
      pitch(ToneMapping.MYOAN, ShakuhachiNote.TSU),
      myoanTsuMeri,
      0.001f,
    )
    assertEquals(
      pitch(ToneMapping.TOZAN, ShakuhachiNote.TSU),
      tozanTsuMeri,
      0.001f,
    )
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
