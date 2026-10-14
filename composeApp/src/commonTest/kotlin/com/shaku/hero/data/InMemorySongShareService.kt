package com.shaku.hero.data

class InMemorySongShareService : SongShareService {
  var sharedTitle: String? = null
    private set
  var sharedText: String? = null
    private set

  override fun share(
    title: String,
    portableText: String,
  ) {
    sharedTitle = title
    sharedText = portableText
  }
}
