package com.shaku.hero.cli

import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.SongNotationParser
import com.shaku.hero.data.SongNoteFilterSummary
import com.shaku.hero.data.SongSource
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GenerateImportedNotationIndexCliTest {
  @Test
  fun indexesEveryTextFileAndSkipsOtherFiles() {
    val temporaryDirectory = Files.createTempDirectory("imported-notation-index-").toFile()
    try {
      val importDirectory = File(temporaryDirectory, "import").apply { mkdirs() }
      val firstSong =
        ShakuhachiSong(
          id = "a",
          title = "First",
          notes =
            List(128) {
              ShakuhachiNoteWithRegister(ShakuhachiNote.RE_M, ShakuhachiRegister.KAN, 1)
            } +
              ShakuhachiNoteWithRegister(ShakuhachiNote.RI_DM, ShakuhachiRegister.DAI_KAN, 1),
        )
      writeSongFile(importDirectory, "A.txt", firstSong)
      writeSongFile(importDirectory, "b.TXT", ShakuhachiSong(id = "b", title = "Second", notes = emptyList()))
      File(importDirectory, "ignored.md").writeText("not a notation file")
      val sourceNamesFile = File(temporaryDirectory, "source-names.json").apply { writeText("{}") }
      val outputFile = File(temporaryDirectory, "catalog.json")

      GenerateImportedNotationIndexCli.main(
        arrayOf(importDirectory.absolutePath, outputFile.absolutePath, sourceNamesFile.absolutePath),
      )

      val songs = Json.decodeFromString<List<ShakuhachiSong>>(outputFile.readText())
      assertEquals(listOf("First", "Second"), songs.map { song -> song.title })
      assertEquals(listOf("imported-notation:A.txt", "imported-notation:b.TXT"), songs.map { song -> song.id })
      assertEquals(listOf("import/A.txt", "import/b.TXT"), songs.map { song -> song.notationResourcePath })
      assertEquals(listOf(SongSource.IMPORTED, SongSource.IMPORTED), songs.map { song -> song.source })
      assertTrue(songs.all { song -> song.notes.isEmpty() })
      assertEquals(
        SongNoteFilterSummary(hasMeri = true, hasDaiMeri = true, hasKan = true, hasDaiKan = true),
        songs.first().noteFilterSummary,
      )
      val sourceTextSize =
        importDirectory
          .listFiles()!!
          .filter { file -> file.extension.equals("txt", ignoreCase = true) }
          .sumOf(File::length)
      assertTrue(outputFile.length() < sourceTextSize)
    } finally {
      temporaryDirectory.deleteRecursively()
    }
  }

  private fun writeSongFile(
    directory: File,
    fileName: String,
    song: ShakuhachiSong,
  ) {
    File(directory, fileName).writeText(SongNotationParser.toSongText(song))
  }
}
