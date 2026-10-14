package com.shaku.hero.data

import android.content.Context
import android.content.Intent

class AndroidSongShareService(
  private val context: Context,
) : SongShareService {
  override fun share(
    title: String,
    portableText: String,
  ) {
    val sendIntent =
      Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, portableText)
      }
    context.startActivity(Intent.createChooser(sendIntent, "Share song").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
  }
}
