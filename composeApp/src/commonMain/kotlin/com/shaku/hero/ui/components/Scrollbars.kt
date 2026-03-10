package com.shaku.hero.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
expect fun CommonVerticalScrollbar(
  scrollState: ScrollState,
  modifier: Modifier = Modifier,
)

@Composable
expect fun CommonHorizontalScrollbar(
  scrollState: ScrollState,
  modifier: Modifier = Modifier,
)
