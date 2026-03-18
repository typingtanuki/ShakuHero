package com.shaku.hero.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.shaku.hero.data.notation.CardSize
import com.shaku.hero.data.notation.NotationSettings
import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.notation.NoteLayout
import com.shaku.hero.data.notation.RegisterGlyphSet
import com.shaku.hero.data.notation.TimingNotation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class AndroidNotationSettingsRepository(
  private val context: Context,
) : NotationSettingsRepository {
  private val settingsKey = stringPreferencesKey("notation_settings")

  override val settings: Flow<NotationSettings> =
    context.dataStore.data.map { prefs ->
      prefs[settingsKey]?.let {
        try {
          Json.decodeFromString<NotationSettings>(it)
        } catch (_: Exception) {
          null
        }
      } ?: NotationSettings(
        noteGlyphSet = NoteGlyphSet.KINKO_KANA,
        registerGlyphSet = RegisterGlyphSet.KANJI,
        cardSize = CardSize.SEMI_PROPORTIONAL,
        timingNotation = TimingNotation.KINKO_DOTS,
        layout = NoteLayout.CARD,
      )
    }

  override suspend fun saveSettings(settings: NotationSettings) {
    context.dataStore.edit {
      it[settingsKey] = Json.encodeToString(settings)
    }
  }
}
