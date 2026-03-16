package com.shaku.hero.ui

import androidx.compose.ui.platform.ClipEntry

/**
 * Creates a ClipEntry from a string.
 * This is a workaround for the lack of a common factory in some Compose versions.
 */
expect fun String.toClipEntry(): ClipEntry
