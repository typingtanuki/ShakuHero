package com.shaku.hero.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
expect fun commonVerticalScrollbar(
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
)

@Composable
expect fun commonHorizontalScrollbar(
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
)
