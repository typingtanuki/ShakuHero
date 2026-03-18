package com.shaku.hero.data

import com.shaku.hero.data.notation.NotationSettings
import kotlinx.coroutines.flow.Flow

interface AppPreferences {
  val shakuhachiLength: Flow<ShakuhachiLength>
  val shakuhachiRegister: Flow<ShakuhachiRegister>
  val notation: Flow<NotationSettings>
  val customNotation: Flow<NotationSettings>

  suspend fun setCustomNotation(notation: NotationSettings)

  suspend fun setNotation(newNotation: NotationSettings)

  suspend fun setShakuhachiLength(length: ShakuhachiLength)

  suspend fun setShakuhachiRegister(register: ShakuhachiRegister)
}
