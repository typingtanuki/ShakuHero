package com.shaku.hero.ui

import androidx.compose.runtime.Composable

/**
 * Common back handler that can be implemented per-platform
 */
@Composable
expect fun BackHandler(
  enabled: Boolean = true,
  onBack: () -> Unit,
)
