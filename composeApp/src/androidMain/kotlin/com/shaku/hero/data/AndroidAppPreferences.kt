package com.shaku.hero.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.shaku.hero.data.notation.NotationPreset
import com.shaku.hero.data.notation.NotationSettings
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
          Json.decodeFromString(value)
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
          Json.decodeFromString(value)
        } catch (_: Exception) {
          NotationPreset.Kinko.toSettings()
        }
      }
    }

  override val pitchMatchPrecision: Flow<Float> =
    context.dataStore.data.map { prefs ->
      (prefs[pitchMatchPrecisionKey]?.toFloatOrNull() ?: 0.8f).coerceIn(0f, 1f)
    }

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

  override suspend fun setVolumeThreshold(threshold: Float) {
    context.dataStore.edit { it[volumeThresholdKey] = threshold.coerceIn(0.0f, 100.0f).toString() }
  }

  override suspend fun setShakuhachiRegister(register: ShakuhachiRegister) {
    context.dataStore.edit { it[registerKey] = register.name }
  }
}
