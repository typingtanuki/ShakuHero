package com.shaku.hero.data

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class JvmAppPreferencesTest {
  @Test
  fun instrumentPitchCalibrationPersistsAcrossInstances() =
    runBlocking {
      val preferences = JvmAppPreferences()
      val previous = preferences.instrumentPitchCalibration.value
      val key = InstrumentPitchCalibrationKey(ShakuhachiNote.RO, ShakuhachiLength.L_1_8, ShakuhachiRegister.OTSU)
      val fallback = ShakuhachiPitchDatabase.getPitches(key.length, key.register).first { it.note == key.note }.frequency
      val entry = InstrumentPitchCalibration.capture(key, fallback, listOf(fallback * 1.01f, fallback * 1.02f))
      val updated = previous.withEntry(entry)

      try {
        preferences.setInstrumentPitchCalibration(updated)
        assertEquals(updated, JvmAppPreferences().instrumentPitchCalibration.value)
      } finally {
        preferences.setInstrumentPitchCalibration(previous)
      }
    }
}
