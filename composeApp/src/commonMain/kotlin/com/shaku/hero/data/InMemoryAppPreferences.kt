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
) : AppPreferences {
  override val notation = MutableStateFlow(initialNotation)
  override val customNotation = MutableStateFlow(initialCustomNotation)
  override val shakuhachiLength = MutableStateFlow(initialLength)
  override val shakuhachiRegister = MutableStateFlow(initialRegister)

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

  override suspend fun setShakuhachiRegister(register: ShakuhachiRegister) {
    shakuhachiRegister.value = register
  }
}
