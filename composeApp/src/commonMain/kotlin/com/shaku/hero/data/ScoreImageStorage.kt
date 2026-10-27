package com.shaku.hero.data

interface ScoreImageStorage {
  fun save(
    imageId: String,
    imageBytes: ByteArray,
  )

  fun load(imageId: String): ByteArray?

  fun delete(imageId: String)
}
