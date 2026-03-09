package com.shaku.hero.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
actual fun commonVerticalScrollbar(
    scrollState: ScrollState,
    modifier: Modifier,
) {
    // Android shows scrollbars automatically with scrollable modifiers or doesn't use this component
}

@Composable
actual fun commonHorizontalScrollbar(
    scrollState: ScrollState,
    modifier: Modifier,
) {
    // Android shows scrollbars automatically with scrollable modifiers or doesn't use this component
}
