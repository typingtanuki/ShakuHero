package com.shaku.hero.cli

import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.SongNotationParser
import com.shaku.hero.data.SongSource
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class GenerateImportedNotationIndexCliTest {
  @Test
  fun indexesEveryTextFileAndSkipsOtherFiles() {
    val temporaryDirectory = Files.createTempDirectory("imported-notation-index-").toFile()
    try {
      val importDirectory = File(temporaryDirectory, "import").apply { mkdirs() }
      writeSongFile(importDirectory, "A.txt", "a", "First")
      writeSongFile(importDirectory, "b.TXT", "b", "Second")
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
    } finally {
      temporaryDirectory.deleteRecursively()
    }
  }

  private fun writeSongFile(
    directory: File,
    fileName: String,
    id: String,
    title: String,
  ) {
    val song = ShakuhachiSong(id = id, title = title, notes = emptyList())
    File(directory, fileName).writeText(SongNotationParser.toSongText(song))
  }
}
