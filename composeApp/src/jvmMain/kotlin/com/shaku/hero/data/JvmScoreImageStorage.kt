package com.shaku.hero.data

import java.io.File
import java.io.IOException

class JvmScoreImageStorage(
  directory: File = File(System.getProperty("user.home"), ".shaku-hero/score-images"),
) : ScoreImageStorage {
  private val directory = directory

  override fun save(
    imageId: String,
    imageBytes: ByteArray,
  ) {
    require(imageId.isSafeScoreImageId())
    if (!directory.exists() && !directory.mkdirs()) throw IOException("Could not create score-image storage.")
    val destination = File(directory, "$imageId.img")
    val temporary = File(directory, "$imageId.img.tmp")
    try {
      temporary.writeBytes(imageBytes)
      if (!temporary.renameTo(destination)) throw IOException("Could not finish saving the score image.")
    } catch (e: Exception) {
      temporary.delete()
      throw e
    }
  }

  override fun load(imageId: String): ByteArray? {
    require(imageId.isSafeScoreImageId())
    val file = File(directory, "$imageId.img")
    return file.takeIf { it.isFile }?.readBytes()
  }

  override fun delete(imageId: String) {
    require(imageId.isSafeScoreImageId())
    val file = File(directory, "$imageId.img")
    if (file.exists() && !file.delete()) throw IOException("Could not delete the score image.")
  }
}

private fun String.isSafeScoreImageId(): Boolean = isNotBlank() && all { it.isLetterOrDigit() || it == '_' || it == '-' }
