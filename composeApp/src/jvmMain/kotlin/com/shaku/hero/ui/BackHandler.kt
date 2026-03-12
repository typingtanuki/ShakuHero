package com.shaku.hero.ui

import androidx.compose.runtime.Composable

/**
 * Desktop implementation of BackHandler (no-op as there's no system back button)
 */
@Composable
actual fun BackHandler(
  enabled: Boolean,
  onBack: () -> Unit,
) {
  // No system back button on desktop
}
