package com.shaku.hero.data

import com.shaku.hero.data.notation.NotationSettings
import kotlinx.coroutines.flow.Flow

interface NotationSettingsRepository {
  val settings: Flow<NotationSettings>

  suspend fun saveSettings(settings: NotationSettings)
}
