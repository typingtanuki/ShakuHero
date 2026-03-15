package com.shaku.hero.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.prefs.Preferences

class JvmAppPreferences : AppPreferences {
  private val prefs = Preferences.userNodeForPackage(JvmAppPreferences::class.java)

  private val _notationStyle =
    MutableStateFlow(
      try {
        NotationStyle.valueOf(prefs.get("notation_style", NotationStyle.KINKO.name))
      } catch (e: Exception) {
        NotationStyle.KINKO
      },
    )
  private val _language =
    MutableStateFlow(
      try {
        AppLanguage.valueOf(prefs.get("language", AppLanguage.ENGLISH.name))
      } catch (e: Exception) {
        AppLanguage.ENGLISH
      },
    )

  override val notationStyle: Flow<NotationStyle> = _notationStyle
  override val language: Flow<AppLanguage> = _language

  override suspend fun setNotationStyle(style: NotationStyle) {
    prefs.put("notation_style", style.name)
    _notationStyle.value = style
  }

  override suspend fun setLanguage(language: AppLanguage) {
    prefs.put("language", language.name)
    _language.value = language
  }
}
