package com.shaku.hero.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.shaku.hero.data.notation.NotationPreset
import com.shaku.hero.data.notation.NotationSettings
import com.shaku.hero.data.notation.withKskGlyphSetMigration
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class AndroidAppPreferences(
  private val context: Context,
) : AppPreferences {
  private val lengthKey = stringPreferencesKey("shakuhachi_length")
  private val registerKey = stringPreferencesKey("shakuhachi_register")
  private val notationKey = stringPreferencesKey("notation")
  private val customNotationKey = stringPreferencesKey("custom_notation")
  private val pitchMatchPrecisionKey = stringPreferencesKey("pitch_match_precision")
  private val volumeThresholdKey = stringPreferencesKey("volume_threshold")
  private val customPitchRangeKey = stringPreferencesKey("custom_pitch_range")
  private val useCustomPitchRangeKey = stringPreferencesKey("use_custom_pitch_range")
  private val tozanPitchCalibrationKey = stringPreferencesKey("tozan_pitch_calibration")
  private val kskPitchCalibrationKey = stringPreferencesKey("ksk_pitch_calibration")
  private val instrumentPitchCalibrationKey = stringPreferencesKey("instrument_pitch_calibration")
  private val showSilentBeatMarkersKey = stringPreferencesKey("show_silent_beat_markers")

  override val shakuhachiLength: Flow<ShakuhachiLength> =
    context.dataStore.data.map { prefs ->
      try {
        ShakuhachiLength.valueOf(prefs[lengthKey] ?: ShakuhachiLength.L_1_8.name)
      } catch (_: Exception) {
        ShakuhachiLength.L_1_8
      }
    }

  override val shakuhachiRegister: Flow<ShakuhachiRegister> =
    context.dataStore.data.map { prefs ->
      try {
        ShakuhachiRegister.valueOf(prefs[registerKey] ?: ShakuhachiRegister.OTSU.name)
      } catch (_: Exception) {
        ShakuhachiRegister.OTSU
      }
    }

  override val notation: Flow<NotationSettings> =
    context.dataStore.data.map { prefs ->
      val value = prefs[notationKey]
      if (value === null) {
        NotationPreset.Kinko.toSettings()
      } else {
        try {
          Json.decodeFromString<NotationSettings>(value).withKskGlyphSetMigration()
        } catch (_: Exception) {
          NotationPreset.Kinko.toSettings()
        }
      }
    }

  override val customNotation: Flow<NotationSettings> =
    context.dataStore.data.map { prefs ->
      val value = prefs[customNotationKey]
      if (value === null) {
        NotationPreset.Kinko.toSettings()
      } else {
        try {
          Json.decodeFromString<NotationSettings>(value).withKskGlyphSetMigration()
        } catch (_: Exception) {
          NotationPreset.Kinko.toSettings()
        }
      }
    }

  override val pitchMatchPrecision: Flow<Float> =
    context.dataStore.data.map { prefs ->
      (prefs[pitchMatchPrecisionKey]?.toFloatOrNull() ?: 0.8f).coerceIn(0f, 1f)
    }

  override val useCustomPitchRange: Flow<Boolean> =
    context.dataStore.data.map { it[useCustomPitchRangeKey]?.toBooleanStrictOrNull() ?: false }

  override val customPitchRange: Flow<CustomPitchRange?> =
    context.dataStore.data.map { prefs ->
      runCatching {
        prefs[customPitchRangeKey]?.let { Json.decodeFromString<CustomPitchRange>(it) }?.takeIf { it.isValid() }
      }.getOrNull()
    }

  override val kskPitchCalibration: Flow<KskPitchCalibration> =
    context.dataStore.data.map { prefs ->
      runCatching {
        prefs[kskPitchCalibrationKey]
          ?.let { Json.decodeFromString<KskPitchCalibration>(it) }
          ?.takeIf { it.isValid() }
      }.getOrNull() ?: KskPitchCalibration()
    }

  override val tozanPitchCalibration: Flow<TozanPitchCalibration> =
    context.dataStore.data.map { prefs ->
      runCatching {
        prefs[tozanPitchCalibrationKey]
          ?.let { Json.decodeFromString<TozanPitchCalibration>(it) }
          ?.takeIf { it.isValid() }
      }.getOrNull() ?: TozanPitchCalibration()
    }

  override val instrumentPitchCalibration: Flow<InstrumentPitchCalibration> =
    context.dataStore.data.map { prefs ->
      runCatching {
        prefs[instrumentPitchCalibrationKey]
          ?.let { Json.decodeFromString<InstrumentPitchCalibration>(it) }
          ?.takeIf { it.isValid() }
      }.getOrNull() ?: InstrumentPitchCalibration.EMPTY
    }

  override val showSilentBeatMarkers: Flow<Boolean> =
    context.dataStore.data.map { it[showSilentBeatMarkersKey]?.toBooleanStrictOrNull() ?: true }

  override val volumeThreshold: Flow<Float> =
    context.dataStore.data.map { prefs ->
      (prefs[volumeThresholdKey]?.toFloatOrNull() ?: 5.0f).coerceIn(0.0f, 100.0f)
    }

  override suspend fun setCustomNotation(notation: NotationSettings) {
    context.dataStore.edit { it[customNotationKey] = Json.encodeToString(notation) }
  }

  override suspend fun setNotation(newNotation: NotationSettings) {
    context.dataStore.edit { it[notationKey] = Json.encodeToString(newNotation) }
  }

  override suspend fun setShakuhachiLength(length: ShakuhachiLength) {
    context.dataStore.edit { it[lengthKey] = length.name }
  }

  override suspend fun setPitchMatchPrecision(precision: Float) {
    context.dataStore.edit { it[pitchMatchPrecisionKey] = precision.coerceIn(0f, 1f).toString() }
  }

  override suspend fun setCustomPitchRange(range: CustomPitchRange?) {
    require(range == null || range.isValid())
    context.dataStore.edit { prefs ->
      if (range == null) prefs.remove(customPitchRangeKey) else prefs[customPitchRangeKey] = Json.encodeToString(range)
    }
  }

  override suspend fun setUseCustomPitchRange(enabled: Boolean) {
    context.dataStore.edit { it[useCustomPitchRangeKey] = enabled.toString() }
  }

  override suspend fun setTozanPitchCalibration(calibration: TozanPitchCalibration) {
    require(calibration.isValid())
    context.dataStore.edit { it[tozanPitchCalibrationKey] = Json.encodeToString(calibration) }
  }

  override suspend fun setKskPitchCalibration(calibration: KskPitchCalibration) {
    require(calibration.isValid())
    context.dataStore.edit { it[kskPitchCalibrationKey] = Json.encodeToString(calibration) }
  }

  override suspend fun setInstrumentPitchCalibration(calibration: InstrumentPitchCalibration) {
    require(calibration.isValid())
    context.dataStore.edit { it[instrumentPitchCalibrationKey] = Json.encodeToString(calibration) }
  }

  override suspend fun setVolumeThreshold(threshold: Float) {
    context.dataStore.edit { it[volumeThresholdKey] = threshold.coerceIn(0.0f, 100.0f).toString() }
  }

  override suspend fun setShakuhachiRegister(register: ShakuhachiRegister) {
    context.dataStore.edit { it[registerKey] = register.name }
  }

  override suspend fun setShowSilentBeatMarkers(show: Boolean) {
    context.dataStore.edit { it[showSilentBeatMarkersKey] = show.toString() }
  }
}
