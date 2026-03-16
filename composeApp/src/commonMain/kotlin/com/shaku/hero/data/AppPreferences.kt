package com.shaku.hero.data

import kotlinx.coroutines.flow.Flow

enum class AppLanguage {
  ENGLISH,
  JAPANESE,
}

enum class NotationStyle {
  KINKO,
  CHIKUHO,
  WESTERN,
  DYNAMIC,
}

enum class CardStyle {
  KANA,
  ENGLISH,
  NUMBER,
}

interface AppPreferences {
  val notationStyle: Flow<NotationStyle>
  val language: Flow<AppLanguage>
  val shakuhachiLength: Flow<ShakuhachiLength>
  val shakuhachiRegister: Flow<ShakuhachiRegister>

  suspend fun setNotationStyle(style: NotationStyle)

  suspend fun setLanguage(language: AppLanguage)

  suspend fun setShakuhachiLength(length: ShakuhachiLength)

  suspend fun setShakuhachiRegister(register: ShakuhachiRegister)
}
