package com.shaku.hero.data

import com.shaku.hero.data.notation.NotationSettings
import kotlinx.coroutines.flow.Flow

interface AppPreferences {
  val shakuhachiLength: Flow<ShakuhachiLength>
  val shakuhachiRegister: Flow<ShakuhachiRegister>
  val notation: Flow<NotationSettings>
  val customNotation: Flow<NotationSettings>
  val pitchMatchPrecision: Flow<Float>
  val volumeThreshold: Flow<Float>
  val customPitchRange: Flow<CustomPitchRange?>
  val useCustomPitchRange: Flow<Boolean>
  val tozanPitchCalibration: Flow<TozanPitchCalibration>
  val kskPitchCalibration: Flow<KskPitchCalibration>
  val instrumentPitchCalibration: Flow<InstrumentPitchCalibration>
  val showSilentBeatMarkers: Flow<Boolean>

  suspend fun setCustomNotation(notation: NotationSettings)

  suspend fun setNotation(newNotation: NotationSettings)

  suspend fun setShakuhachiLength(length: ShakuhachiLength)

  suspend fun setPitchMatchPrecision(precision: Float)

  suspend fun setVolumeThreshold(threshold: Float)

  suspend fun setCustomPitchRange(range: CustomPitchRange?)

  suspend fun setUseCustomPitchRange(enabled: Boolean)

  suspend fun setTozanPitchCalibration(calibration: TozanPitchCalibration)

  suspend fun setKskPitchCalibration(calibration: KskPitchCalibration)

  suspend fun setInstrumentPitchCalibration(calibration: InstrumentPitchCalibration)

  suspend fun setShakuhachiRegister(register: ShakuhachiRegister)

  suspend fun setShowSilentBeatMarkers(show: Boolean)
}
