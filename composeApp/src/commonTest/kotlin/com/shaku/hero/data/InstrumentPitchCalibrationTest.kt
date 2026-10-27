package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InstrumentPitchCalibrationTest {
  @Test
  fun measuredTargetAppliesOnlyToItsLengthAndRegister() {
    val length = ShakuhachiLength.L_1_8
    val key = InstrumentPitchCalibrationKey(ShakuhachiNote.RO, length, ShakuhachiRegister.OTSU)
    val fallback = frequencyFor(key.note, length, key.register)
    val measurements = listOf(fallback * 1.01f, fallback * 1.02f, fallback * 1.03f)
    val entry = InstrumentPitchCalibration.capture(key, fallback, measurements)
    val calibration = InstrumentPitchCalibration.EMPTY.withEntry(entry)

    assertTrue(calibration.isValid())
    val target = calibration.targetFor(key, fallback) ?: error("Expected a measured pitch target")
    assertTrue(target.frequency > fallback)
    assertTrue(target.acceptedFrequencyRange!!.contains(target.frequency))

    val selected = frequencyFor(key.note, length, key.register, calibration)
    val otherLength = frequencyFor(key.note, ShakuhachiLength.L_1_6, key.register, calibration)
    assertTrue(ShakuhachiPitchDatabase.matchesPitch(fallback, key.note, length, key.register))
    assertFalse(
      ShakuhachiPitchDatabase.matchesPitch(
        frequencyFor(ShakuhachiNote.RE, length, key.register),
        key.note,
        length,
        key.register,
      ),
    )
    val otherRegister = frequencyFor(key.note, length, ShakuhachiRegister.KAN, calibration)
    val selectedSongTarget =
      ShakuhachiPitchDatabase.resolvePitchTarget(
        ShakuhachiNoteWithRegister(key.note, key.register, 1),
        length,
        null,
        TozanPitchCalibration(),
        KskPitchCalibration(),
        instrumentCalibration = calibration,
      ) ?: error("Expected the measured target to resolve for playback")
    val fallbackSongTarget =
      ShakuhachiPitchDatabase.resolvePitchTarget(
        ShakuhachiNoteWithRegister(key.note, key.register, 1),
        length,
        null,
        TozanPitchCalibration(),
        KskPitchCalibration(),
      ) ?: error("Expected the equal-tempered fallback to resolve")

    assertEquals(target.frequency, selectedSongTarget.frequency)
    assertEquals(fallback, fallbackSongTarget.frequency)
    assertEquals(target.frequency, selected)
    assertEquals(frequencyFor(key.note, ShakuhachiLength.L_1_6, key.register), otherLength)
    assertEquals(frequencyFor(key.note, length, ShakuhachiRegister.KAN), otherRegister)
  }

  private fun frequencyFor(
    note: ShakuhachiNote,
    length: ShakuhachiLength,
    register: ShakuhachiRegister,
    calibration: InstrumentPitchCalibration = InstrumentPitchCalibration.EMPTY,
  ): Float =
    ShakuhachiPitchDatabase
      .getPitches(length, register, instrumentCalibration = calibration)
      .first { it.note == note }
      .frequency

  @Test
  fun unsupportedNotesAndOutOfRangeMeasurementsAreRejected() {
    val unsupportedKey = InstrumentPitchCalibrationKey(ShakuhachiNote.KSK_U, ShakuhachiLength.L_1_8, ShakuhachiRegister.KAN)
    assertFalse(unsupportedKey.isSupported())
    assertFalse(InstrumentPitchCalibration(listOf(InstrumentPitchCalibrationEntry(unsupportedKey, 0f, 0f, 0f))).isValid())

    assertFailsWith<IllegalArgumentException> {
      InstrumentPitchCalibration.capture(
        InstrumentPitchCalibrationKey(ShakuhachiNote.RO, ShakuhachiLength.L_1_8, ShakuhachiRegister.OTSU),
        293.66f,
        listOf(293.66f, 293.66f * 2f),
      )
    }
  }
}
