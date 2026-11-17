package com.shaku.hero.ui.components

import com.shaku.hero.viewmodel.HeroUiState
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SongPlaybackActionStateTest {
  @Test
  fun pauseActionRemainsAvailableDuringCountdown() {
    assertTrue(HeroUiState(countdownSeconds = 3).shouldShowPauseAction)
    assertTrue(HeroUiState(isPlaying = true).shouldShowPauseAction)
    assertFalse(HeroUiState().shouldShowPauseAction)
  }
}
