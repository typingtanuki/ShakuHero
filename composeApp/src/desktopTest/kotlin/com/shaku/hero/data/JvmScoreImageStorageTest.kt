package com.shaku.hero.data

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertNull

class JvmScoreImageStorageTest {
  @Test
  fun imageBytesSurviveReloadAndAreRemovedWhenDeleted() {
    val directory = Files.createTempDirectory("shaku-score-images").toFile()
    try {
      val imageBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x00, 0x7f)
      JvmScoreImageStorage(directory).save("score_1", imageBytes)

      assertContentEquals(imageBytes, JvmScoreImageStorage(directory).load("score_1"))
      JvmScoreImageStorage(directory).delete("score_1")
      assertNull(JvmScoreImageStorage(directory).load("score_1"))
    } finally {
      directory.deleteRecursively()
    }
  }
}
