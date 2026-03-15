package com.shaku.hero.data

import kotlinx.coroutines.flow.Flow

enum class AppLanguage {
  ENGLISH,
  JAPANESE,
}

enum class NotationStyle {
  KINKO,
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

  suspend fun setNotationStyle(style: NotationStyle)

  suspend fun setLanguage(language: AppLanguage)
}
