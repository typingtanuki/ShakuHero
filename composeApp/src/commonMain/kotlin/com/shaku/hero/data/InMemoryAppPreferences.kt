package com.shaku.hero.data

import com.shaku.hero.data.notation.NotationPreset
import com.shaku.hero.data.notation.NotationSettings
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Functional in-memory implementation of AppPreferences for testing or non-persistent use.
 */
class InMemoryAppPreferences(
  initialNotation: NotationSettings = NotationPreset.Kinko.toSettings(),
  initialCustomNotation: NotationSettings = NotationPreset.Kinko.toSettings(),
  initialLength: ShakuhachiLength = ShakuhachiLength.L_1_8,
  initialRegister: ShakuhachiRegister = ShakuhachiRegister.OTSU,
  initialPitchMatchPrecision: Float = 0.8f,
  initialVolumeThreshold: Float = 5.0f,
) : AppPreferences {
  override val notation = MutableStateFlow(initialNotation)
  override val customNotation = MutableStateFlow(initialCustomNotation)
  override val shakuhachiLength = MutableStateFlow(initialLength)
  override val shakuhachiRegister = MutableStateFlow(initialRegister)
  override val pitchMatchPrecision = MutableStateFlow(initialPitchMatchPrecision)
  override val volumeThreshold = MutableStateFlow(initialVolumeThreshold)
  override val customPitchRange = MutableStateFlow<CustomPitchRange?>(null)
  override val useCustomPitchRange = MutableStateFlow(false)
  override val tozanPitchCalibration = MutableStateFlow(TozanPitchCalibration())
  override val kskPitchCalibration = MutableStateFlow(KskPitchCalibration())
  override val instrumentPitchCalibration = MutableStateFlow(InstrumentPitchCalibration.EMPTY)
  override val showSilentBeatMarkers = MutableStateFlow(true)

  override suspend fun setNotation(newNotation: NotationSettings) {
    println(newNotation.timingNotation)
    notation.value = newNotation
  }

  override suspend fun setCustomNotation(notation: NotationSettings) {
    customNotation.value = notation
  }

  override suspend fun setShakuhachiLength(length: ShakuhachiLength) {
    shakuhachiLength.value = length
  }

  override suspend fun setPitchMatchPrecision(precision: Float) {
    pitchMatchPrecision.value = precision.coerceIn(0f, 1f)
  }

  override suspend fun setVolumeThreshold(threshold: Float) {
    volumeThreshold.value = threshold.coerceIn(0.0f, 100.0f)
  }

  override suspend fun setCustomPitchRange(range: CustomPitchRange?) {
    require(range == null || range.isValid())
    customPitchRange.value = range
  }

  override suspend fun setUseCustomPitchRange(enabled: Boolean) {
    useCustomPitchRange.value = enabled
  }

  override suspend fun setTozanPitchCalibration(calibration: TozanPitchCalibration) {
    require(calibration.isValid())
    tozanPitchCalibration.value = calibration
  }

  override suspend fun setKskPitchCalibration(calibration: KskPitchCalibration) {
    require(calibration.isValid())
    kskPitchCalibration.value = calibration
  }

  override suspend fun setInstrumentPitchCalibration(calibration: InstrumentPitchCalibration) {
    require(calibration.isValid())
    instrumentPitchCalibration.value = calibration
  }

  override suspend fun setShakuhachiRegister(register: ShakuhachiRegister) {
    shakuhachiRegister.value = register
  }

  override suspend fun setShowSilentBeatMarkers(show: Boolean) {
    showSilentBeatMarkers.value = show
  }
}
