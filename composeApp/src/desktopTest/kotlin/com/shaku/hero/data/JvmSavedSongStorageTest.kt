package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class JvmSavedSongStorageTest {
  @Test
  fun persistsAndDeletesSongsWithoutLosingModelData() {
    val directory = Files.createTempDirectory("shaku-songs").toFile()
    try {
      val song =
        ShakuhachiSong(
          id = "saved_test",
          title = "My title",
          notes = listOf(ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 4)),
          initialTempoBpm = 93f,
        )
      JvmSavedSongStorage(directory).save(song)

      assertEquals(listOf(song), JvmSavedSongStorage(directory).load())
      JvmSavedSongStorage(directory).delete(song.id)
      assertTrue(JvmSavedSongStorage(directory).load().isEmpty())
    } finally {
      directory.deleteRecursively()
    }
  }

  @Test
  fun rejectsUnsafeSongIds() {
    val directory = Files.createTempDirectory("shaku-songs").toFile()
    try {
      val song = ShakuhachiSong(id = "../outside", title = "Unsafe", notes = emptyList())

      assertFailsWith<IllegalArgumentException> { JvmSavedSongStorage(directory).save(song) }
      assertTrue(directory.listFiles().isNullOrEmpty())
    } finally {
      directory.deleteRecursively()
    }
  }
}
