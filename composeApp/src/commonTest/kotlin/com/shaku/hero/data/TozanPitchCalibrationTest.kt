package com.shaku.hero.data

import com.shaku.hero.data.notation.NotationPreset
import com.shaku.hero.data.notation.ToneMapping
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TozanPitchCalibrationTest {
  @Test
  fun capturesPerNoteModifierRegisterCenterAndObservedRange() {
    val key = TozanPitchCalibrationKey(ShakuhachiNote.TSU, TozanPitchModifier.MERI, ShakuhachiRegister.OTSU)
    val baseFrequency = pitchFor(ShakuhachiNote.TSU)
    val observed = listOf(-115f, -100f, -95f).map { cents -> baseFrequency * 2.0.pow(cents / 1200.0).toFloat() }
    val entry = TozanPitchCalibration.capture(key, baseFrequency, observed)
    val calibration = TozanPitchCalibration().withEntry(entry)

    assertTrue(calibration.isValid())
    assertEquals(key, calibration.entryFor(key)?.key)
    assertTrue(entry.minimumCents < entry.centerCents)
    assertTrue(entry.centerCents < entry.maximumCents)
    assertEquals(calibration, Json.decodeFromString(Json.encodeToString(calibration)))
  }

  @Test
  fun myoanMeriUsesTheBaseReferenceWithoutKinkoOffset() {
    val baseFrequency = pitchFor(ShakuhachiNote.TSU)
    val note = ShakuhachiNoteWithRegister(ShakuhachiNote.TSU_M, ShakuhachiRegister.OTSU, 4)
    val target =
      ShakuhachiPitchDatabase.resolvePitchTarget(
        note,
        NotationPreset.Myoan.toSettings(),
        ShakuhachiLength.L_1_8,
        null,
        TozanPitchCalibration(),
      )

    assertNotNull(target)
    assertEquals(baseFrequency, target.frequency)
    assertNull(target.acceptedFrequencyRange)
    val numberTarget =
      ShakuhachiPitchDatabase.resolvePitchTarget(
        note,
        NotationPreset.MyoanNumbers.toSettings(),
        ShakuhachiLength.L_1_8,
        null,
        TozanPitchCalibration(),
      )
    assertNotNull(numberTarget)
    assertEquals(target.frequency, numberTarget.frequency)
  }

  @Test
  fun tozanToneMappingUsesIntervalFallbackUntilCalibrated() {
    val settings = NotationPreset.Kinko.toSettings().copy(toneMapping = ToneMapping.TOZAN)
    val note = ShakuhachiNoteWithRegister(ShakuhachiNote.TSU_M, ShakuhachiRegister.OTSU, 4)
    val baseFrequency = pitchFor(ShakuhachiNote.TSU)
    val key = TozanPitchCalibrationKey(ShakuhachiNote.TSU, TozanPitchModifier.MERI, ShakuhachiRegister.OTSU)
    val entry = TozanPitchCalibration.capture(key, baseFrequency, listOf(baseFrequency * 0.94f, baseFrequency * 0.95f))

    val fallback =
      ShakuhachiPitchDatabase.resolvePitchTarget(
        note,
        settings,
        ShakuhachiLength.L_1_8,
        null,
        TozanPitchCalibration(),
      )
    assertNotNull(fallback)
    assertTrue(fallback.frequency < baseFrequency)
    assertNull(fallback.acceptedFrequencyRange)
    assertNotNull(
      ShakuhachiPitchDatabase.resolvePitchTarget(
        note,
        settings,
        ShakuhachiLength.L_1_8,
        null,
        TozanPitchCalibration().withEntry(entry),
      ),
    )
  }

  @Test
  fun calibratedMeriAndKariResolveAgainstTheBasePitchNotKinkoVariantPitch() {
    val baseFrequency = pitchFor(ShakuhachiNote.TSU)
    val meriKey = TozanPitchCalibrationKey(ShakuhachiNote.TSU, TozanPitchModifier.MERI, ShakuhachiRegister.OTSU)
    val kariKey = TozanPitchCalibrationKey(ShakuhachiNote.TSU, TozanPitchModifier.KARI, ShakuhachiRegister.OTSU)
    val meri = TozanPitchCalibration.capture(meriKey, baseFrequency, listOf(baseFrequency * 0.94f, baseFrequency * 0.95f))
    val kari = TozanPitchCalibration.capture(kariKey, baseFrequency, listOf(baseFrequency * 1.03f, baseFrequency * 1.04f))
    val calibration = TozanPitchCalibration().withEntry(meri).withEntry(kari)
    val settings = NotationPreset.Tozan.toSettings()
    val meriNote = ShakuhachiNoteWithRegister(ShakuhachiNote.TSU_M, ShakuhachiRegister.OTSU, 4)
    val kariNote = ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 4, kari = true)

    assertNotNull(ShakuhachiPitchDatabase.resolvePitchTarget(meriNote, settings, ShakuhachiLength.L_1_8, null, TozanPitchCalibration()))
    assertNotNull(ShakuhachiPitchDatabase.resolvePitchTarget(meriNote, settings, ShakuhachiLength.L_1_8, null, calibration))
    val kariTarget = ShakuhachiPitchDatabase.resolvePitchTarget(kariNote, settings, ShakuhachiLength.L_1_8, null, calibration)
    assertNotNull(kariTarget)
    assertTrue(kariTarget.frequency > baseFrequency)
    assertNotNull(kariTarget.acceptedFrequencyRange)
  }

  private fun pitchFor(note: ShakuhachiNote): Float {
    val pitches = ShakuhachiPitchDatabase.getPitches(ShakuhachiLength.L_1_8, ShakuhachiRegister.OTSU)
    return pitches.first { it.note == note }.frequency
  }
}
