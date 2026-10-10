package com.shaku.hero.viewmodel

import androidx.lifecycle.ViewModel
import com.shaku.hero.data.AppPreferences
import com.shaku.hero.data.notation.CardSize
import com.shaku.hero.data.notation.NotationSettings
import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.notation.NoteLayout
import com.shaku.hero.data.notation.RegisterGlyphSet
import com.shaku.hero.data.notation.TimingNotation
import com.shaku.hero.data.notation.ToneMapping
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
  private val preferences: AppPreferences,
) : ViewModel() {
  private val settingsScope = CoroutineScope(Dispatchers.Default + SupervisorJob())

  val customNotation: StateFlow<NotationSettings> =
    preferences.customNotation.stateIn(
      scope = settingsScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue =
        NotationSettings(
          noteGlyphSet = NoteGlyphSet.KINKO_KANA,
          registerGlyphSet = RegisterGlyphSet.KANJI,
          cardSize = CardSize.SEMI_PROPORTIONAL,
          timingNotation = TimingNotation.KINKO_DOTS,
          layout = NoteLayout.CARD,
        ),
    )

  val pitchMatchPrecision: StateFlow<Float> =
    preferences.pitchMatchPrecision.stateIn(
      scope = settingsScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = 0.8f,
    )

  val volumeThreshold: StateFlow<Float> =
    preferences.volumeThreshold.stateIn(
      scope = settingsScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = 5.0f,
    )

  fun updateNoteGlyphSet(value: NoteGlyphSet) {
    updateSettings(customNotation.value.copy(noteGlyphSet = value))
  }

  fun updateRegisterGlyphSet(value: RegisterGlyphSet) {
    updateSettings(customNotation.value.copy(registerGlyphSet = value))
  }

  fun updateCardSize(value: CardSize) {
    updateSettings(customNotation.value.copy(cardSize = value))
  }

  fun updateTimingNotation(value: TimingNotation) {
    updateSettings(customNotation.value.copy(timingNotation = value))
  }

  fun updateToneMapping(value: ToneMapping) {
    updateSettings(customNotation.value.copy(toneMapping = value))
  }

  fun updatePitchMatchPrecision(value: Float) {
    settingsScope.launch {
      preferences.setPitchMatchPrecision(value.coerceIn(0f, 1f))
    }
  }

  fun updateVolumeThreshold(value: Float) {
    settingsScope.launch {
      preferences.setVolumeThreshold(value.coerceIn(0f, 100f))
    }
  }

  private fun updateSettings(settings: NotationSettings) {
    settingsScope.launch {
      // Force CARD layout for custom notation as other layouts (Dynamic, Western)
      // are handled by specific presets or modes and don't use these custom settings.
      preferences.setCustomNotation(settings.copy(layout = NoteLayout.CARD))
    }
  }

  override fun onCleared() {
    super.onCleared()
    settingsScope.cancel()
  }
}
