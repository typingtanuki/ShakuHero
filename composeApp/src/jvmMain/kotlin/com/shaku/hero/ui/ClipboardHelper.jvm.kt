package com.shaku.hero.ui

import androidx.compose.ui.platform.ClipEntry
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

/**
 * JVM (Desktop) implementation for creating a ClipEntry from a string.
 * This also ensures it works with the system clipboard on Desktop.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
actual fun String.toClipEntry(): ClipEntry {
  // We use the native AWT clipboard for desktop to ensure reliable string copy
  val selection = StringSelection(this)
  Toolkit.getDefaultToolkit().systemClipboard.setContents(selection, selection)
  // Return a ClipEntry wrapping the selection for Compose compatibility
  return ClipEntry(selection)
}
