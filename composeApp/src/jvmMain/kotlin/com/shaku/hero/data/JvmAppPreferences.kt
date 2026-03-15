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
  private val _shakuhachiLength =
    MutableStateFlow(
      try {
        ShakuhachiLength.valueOf(prefs.get("shakuhachi_length", ShakuhachiLength.L_1_8.name))
      } catch (e: Exception) {
        ShakuhachiLength.L_1_8
      },
    )
  private val _shakuhachiRegister =
    MutableStateFlow(
      try {
        ShakuhachiRegister.valueOf(prefs.get("shakuhachi_register", ShakuhachiRegister.OTSU.name))
      } catch (e: Exception) {
        ShakuhachiRegister.OTSU
      },
    )

  override val notationStyle: Flow<NotationStyle> = _notationStyle
  override val language: Flow<AppLanguage> = _language
  override val shakuhachiLength: Flow<ShakuhachiLength> = _shakuhachiLength
  override val shakuhachiRegister: Flow<ShakuhachiRegister> = _shakuhachiRegister

  override suspend fun setNotationStyle(style: NotationStyle) {
    prefs.put("notation_style", style.name)
    _notationStyle.value = style
  }

  override suspend fun setLanguage(language: AppLanguage) {
    prefs.put("language", language.name)
    _language.value = language
  }

  override suspend fun setShakuhachiLength(length: ShakuhachiLength) {
    prefs.put("shakuhachi_length", length.name)
    _shakuhachiLength.value = length
  }

  override suspend fun setShakuhachiRegister(register: ShakuhachiRegister) {
    prefs.put("shakuhachi_register", register.name)
    _shakuhachiRegister.value = register
  }
}
