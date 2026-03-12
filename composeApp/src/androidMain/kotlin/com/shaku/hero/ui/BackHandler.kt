package com.shaku.hero.ui

import androidx.compose.runtime.Composable

/**
 * Android implementation of BackHandler using the official component
 */
@Composable
actual fun BackHandler(
  enabled: Boolean,
  onBack: () -> Unit,
) {
  androidx.activity.compose.BackHandler(enabled, onBack)
}
