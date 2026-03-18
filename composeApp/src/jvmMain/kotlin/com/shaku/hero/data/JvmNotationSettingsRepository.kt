package com.shaku.hero.data

import com.shaku.hero.data.notation.CardSize
import com.shaku.hero.data.notation.NotationSettings
import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.notation.NoteLayout
import com.shaku.hero.data.notation.RegisterGlyphSet
import com.shaku.hero.data.notation.TimingNotation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.prefs.Preferences

class JvmNotationSettingsRepository : NotationSettingsRepository {
  private val prefs = Preferences.userNodeForPackage(JvmNotationSettingsRepository::class.java)
  private val key = "notation_settings"

  private val defaultSettings =
    NotationSettings(
      noteGlyphSet = NoteGlyphSet.KINKO_KANA,
      registerGlyphSet = RegisterGlyphSet.KANJI,
      cardSize = CardSize.SEMI_PROPORTIONAL,
      timingNotation = TimingNotation.KINKO_DOTS,
      layout = NoteLayout.CARD,
    )

  private val _settings =
    MutableStateFlow(
      prefs.get(key, null)?.let {
        try {
          Json.decodeFromString<NotationSettings>(it)
        } catch (_: Exception) {
          null
        }
      } ?: defaultSettings,
    )

  override val settings: Flow<NotationSettings> = _settings

  override suspend fun saveSettings(settings: NotationSettings) {
    prefs.put(key, Json.encodeToString(settings))
    _settings.value = settings
  }
}
