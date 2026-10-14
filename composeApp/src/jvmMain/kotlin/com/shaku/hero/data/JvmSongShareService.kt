package com.shaku.hero.data

import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

class JvmSongShareService : SongShareService {
  override fun share(
    title: String,
    portableText: String,
  ) {
    val selection = StringSelection(portableText)
    Toolkit.getDefaultToolkit().systemClipboard.setContents(selection, selection)
  }
}
