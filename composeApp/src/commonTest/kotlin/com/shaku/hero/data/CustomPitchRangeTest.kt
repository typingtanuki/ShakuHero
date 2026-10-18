package com.shaku.hero.data

import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class CustomPitchRangeTest {
  @Test
  fun mapsRegisterEndpointsAndIntermediateNotes() {
    val range = CustomPitchRange(100f, 200f, 200f, 400f)

    assertEquals(100f, range.frequency(ShakuhachiNote.RO, ShakuhachiRegister.OTSU))
    assertEquals(100f / 2.0.pow(1.0 / 12.0).toFloat(), range.frequency(ShakuhachiNote.RO_M, ShakuhachiRegister.OTSU), 0.01f)
    assertEquals(200f, range.frequency(ShakuhachiNote.HI, ShakuhachiRegister.OTSU))
    assertEquals(200f, range.frequency(ShakuhachiNote.RO, ShakuhachiRegister.KAN))
    assertEquals(400f, range.frequency(ShakuhachiNote.HI, ShakuhachiRegister.KAN))
    assertEquals(100f * kotlin.math.sqrt(2f), range.frequency(ShakuhachiNote.CHI_M, ShakuhachiRegister.OTSU), 0.01f)
  }

  @Test
  fun pitchDatabaseUsesTheCalibratedEndpoints() {
    val range = CustomPitchRange(100f, 200f, 250f, 500f)
    val otsuPitches = ShakuhachiPitchDatabase.getPitches(ShakuhachiLength.L_1_8, ShakuhachiRegister.OTSU, range)
    val kanPitches = ShakuhachiPitchDatabase.getPitches(ShakuhachiLength.L_1_8, ShakuhachiRegister.KAN, range)
    val standardOtsu = ShakuhachiPitchDatabase.getPitches(ShakuhachiLength.L_1_8, ShakuhachiRegister.OTSU)
    val standardKan = ShakuhachiPitchDatabase.getPitches(ShakuhachiLength.L_1_8, ShakuhachiRegister.KAN)

    assertNotEquals(
      standardOtsu.single { it.note == ShakuhachiNote.RO }.frequency,
      otsuPitches.single { it.note == ShakuhachiNote.RO }.frequency,
    )
    assertNotEquals(
      standardKan.single { it.note == ShakuhachiNote.RO }.frequency,
      kanPitches.single { it.note == ShakuhachiNote.RO }.frequency,
    )
    assertEquals(100f, otsuPitches.single { it.note == ShakuhachiNote.RO }.frequency)
    assertEquals(200f, otsuPitches.single { it.note == ShakuhachiNote.HI }.frequency)
    assertEquals(250f, kanPitches.single { it.note == ShakuhachiNote.RO }.frequency)
    assertEquals(500f, kanPitches.single { it.note == ShakuhachiNote.HI }.frequency)
  }

  @Test
  fun customRangeDoesNotApplyOtsuCalibrationToDaiKan() {
    val range = CustomPitchRange(100f, 200f, 250f, 500f)
    val standard = ShakuhachiPitchDatabase.getPitches(ShakuhachiLength.L_1_8, ShakuhachiRegister.DAI_KAN)
    val custom = ShakuhachiPitchDatabase.getPitches(ShakuhachiLength.L_1_8, ShakuhachiRegister.DAI_KAN, range)

    assertEquals(standard, custom)
  }

  @Test
  fun rejectsInvalidCalibratedRanges() {
    assertTrue(CustomPitchRange(100f, 200f, 200f, 400f).isValid())
    assertFalse(CustomPitchRange(200f, 100f, 200f, 400f).isValid())
    assertFalse(CustomPitchRange(0f, 100f, 200f, 400f).isValid())
  }
}
