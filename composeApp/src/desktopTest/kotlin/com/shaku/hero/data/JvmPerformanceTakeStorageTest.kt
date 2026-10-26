package com.shaku.hero.data

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class JvmPerformanceTakeStorageTest {
  @Test
  fun takeIsPersistedAndCanBeDeleted() {
    val directory = Files.createTempDirectory("performance-take-test").toFile()
    try {
      val storage = JvmPerformanceTakeStorage(directory)
      val take = PerformanceTake("song/unsafe-id", 44100, 3, 0.25f, shortArrayOf(-32768, -100, 0, 100, 32767))
      storage.save(take)

      val loaded = JvmPerformanceTakeStorage(directory).load(take.songId)
      assertEquals(take.songId, loaded?.songId)
      assertEquals(take.sampleRate, loaded?.sampleRate)
      assertEquals(take.startNoteIndex, loaded?.startNoteIndex)
      assertEquals(take.startNoteProgress, loaded?.startNoteProgress)
      assertContentEquals(take.samples, loaded?.samples)

      storage.delete(take.songId)
      assertEquals(null, storage.load(take.songId))
    } finally {
      directory.deleteRecursively()
    }
  }
}
