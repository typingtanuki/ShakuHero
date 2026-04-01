package com.shaku.hero.data

import com.shaku.hero.data.notation.NotationPreset
import com.shaku.hero.data.notation.NotationSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.prefs.Preferences

class JvmAppPreferences : AppPreferences {
  private val lengthKey = "shakuhachi_length"
  private val registerKey = "shakuhachi_register"
  private val notationKey = "notation"
  private val customNotationKey = "custom_notation"
  private val pitchMatchPrecisionKey = "pitch_match_precision"
  private val volumeThresholdKey = "volume_threshold"

  private val prefs = Preferences.userNodeForPackage(JvmAppPreferences::class.java)

  override val notation =
    MutableStateFlow(
      try {
        Json.decodeFromString<NotationSettings>(
          prefs.get(
            notationKey,
            Json.encodeToString(
              NotationPreset.Kinko.toSettings(),
            ),
          ),
        )
      } catch (_: Exception) {
        NotationPreset.Kinko.toSettings()
      },
    )

  override val customNotation =
    MutableStateFlow(
      try {
        Json.decodeFromString<NotationSettings>(
          prefs.get(
            customNotationKey,
            Json.encodeToString(
              NotationPreset.Kinko.toSettings(),
            ),
          ),
        )
      } catch (_: Exception) {
        NotationPreset.Kinko.toSettings()
      },
    )

  override val shakuhachiLength =
    MutableStateFlow(
      try {
        ShakuhachiLength.valueOf(prefs.get(lengthKey, ShakuhachiLength.L_1_8.name))
      } catch (_: Exception) {
        ShakuhachiLength.L_1_8
      },
    )
  override val shakuhachiRegister =
    MutableStateFlow(
      try {
        ShakuhachiRegister.valueOf(prefs.get(registerKey, ShakuhachiRegister.OTSU.name))
      } catch (_: Exception) {
        ShakuhachiRegister.OTSU
      },
    )

  override val pitchMatchPrecision =
    MutableStateFlow(
      try {
        prefs.get(pitchMatchPrecisionKey, "0.8").toFloat().coerceIn(0f, 1f)
      } catch (_: Exception) {
        0.8f
      },
    )

  override val volumeThreshold =
    MutableStateFlow(
      try {
        prefs.get(volumeThresholdKey, "5.0").toFloat().coerceIn(0.0f, 100.0f)
      } catch (_: Exception) {
        5.0f
      },
    )

  override suspend fun setCustomNotation(notation: NotationSettings) {
    prefs.put(customNotationKey, Json.encodeToString(notation))
    customNotation.value = notation
  }

  override suspend fun setNotation(newNotation: NotationSettings) {
    prefs.put(notationKey, Json.encodeToString(newNotation))
    this.notation.value = newNotation
  }

  override suspend fun setShakuhachiLength(length: ShakuhachiLength) {
    prefs.put(lengthKey, length.name)
    shakuhachiLength.value = length
  }

  override suspend fun setPitchMatchPrecision(precision: Float) {
    val clamped = precision.coerceIn(0f, 1f)
    prefs.put(pitchMatchPrecisionKey, clamped.toString())
    pitchMatchPrecision.value = clamped
  }

  override suspend fun setVolumeThreshold(threshold: Float) {
    val clamped = threshold.coerceIn(0.0f, 100.0f)
    prefs.put(volumeThresholdKey, clamped.toString())
    volumeThreshold.value = clamped
  }

  override suspend fun setShakuhachiRegister(register: ShakuhachiRegister) {
    prefs.put(registerKey, register.name)
    shakuhachiRegister.value = register
  }
}
