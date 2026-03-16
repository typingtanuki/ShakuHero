package com.shaku.hero.ui

import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry

/**
 * Android implementation for creating a ClipEntry from a string.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
actual fun String.toClipEntry(): ClipEntry = ClipEntry(ClipData.newPlainText("Shakuhachi Song", this))
