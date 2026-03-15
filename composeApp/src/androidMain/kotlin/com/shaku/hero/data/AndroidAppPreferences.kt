package com.shaku.hero.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class AndroidAppPreferences(
  private val context: Context,
) : AppPreferences {
  private val notationKey = stringPreferencesKey("notation_style")
  private val languageKey = stringPreferencesKey("language")
  private val lengthKey = stringPreferencesKey("shakuhachi_length")
  private val registerKey = stringPreferencesKey("shakuhachi_register")

  override val notationStyle: Flow<NotationStyle> =
    context.dataStore.data.map { prefs ->
      try {
        NotationStyle.valueOf(prefs[notationKey] ?: NotationStyle.KINKO.name)
      } catch (e: Exception) {
        NotationStyle.KINKO
      }
    }

  override val language: Flow<AppLanguage> =
    context.dataStore.data.map { prefs ->
      try {
        AppLanguage.valueOf(prefs[languageKey] ?: AppLanguage.ENGLISH.name)
      } catch (e: Exception) {
        AppLanguage.ENGLISH
      }
    }

  override val shakuhachiLength: Flow<ShakuhachiLength> =
    context.dataStore.data.map { prefs ->
      try {
        ShakuhachiLength.valueOf(prefs[lengthKey] ?: ShakuhachiLength.L_1_8.name)
      } catch (e: Exception) {
        ShakuhachiLength.L_1_8
      }
    }

  override val shakuhachiRegister: Flow<ShakuhachiRegister> =
    context.dataStore.data.map { prefs ->
      try {
        ShakuhachiRegister.valueOf(prefs[registerKey] ?: ShakuhachiRegister.OTSU.name)
      } catch (e: Exception) {
        ShakuhachiRegister.OTSU
      }
    }

  override suspend fun setNotationStyle(style: NotationStyle) {
    context.dataStore.edit { it[notationKey] = style.name }
  }

  override suspend fun setLanguage(language: AppLanguage) {
    context.dataStore.edit { it[languageKey] = language.name }
  }

  override suspend fun setShakuhachiLength(length: ShakuhachiLength) {
    context.dataStore.edit { it[lengthKey] = length.name }
  }

  override suspend fun setShakuhachiRegister(register: ShakuhachiRegister) {
    context.dataStore.edit { it[registerKey] = register.name }
  }
}
