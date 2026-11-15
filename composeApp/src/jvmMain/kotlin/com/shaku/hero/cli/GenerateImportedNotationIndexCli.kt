package com.shaku.hero.cli

import com.shaku.hero.data.SongNotationParser
import com.shaku.hero.data.SongNoteFilterSummary
import com.shaku.hero.data.SongSource
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

object GenerateImportedNotationIndexCli {
  @JvmStatic
  fun main(args: Array<String>) {
    require(args.size == 3) { "Expected notation directory, output path, and source-name map" }
    val notationDirectory = File(args[0])
    val outputFile = File(args[1])
    val sourceNames = Json.decodeFromString<Map<String, String>>(File(args[2]).readText())
    val songs =
      requireNotNull(notationDirectory.listFiles()) { "Unable to read imported notation directory: $notationDirectory" }
        .filter { file -> file.isFile && file.extension.equals("txt", ignoreCase = true) }
        .sortedBy(File::getName)
        .map { file ->
          val parsedSong = SongNotationParser.parseSongText(file.readText())
          parsedSong.copy(
            id = "imported-notation:${file.name}",
            title = sourceNames[file.name] ?: parsedSong.title,
            notes = emptyList(),
            kinkoScoreTiming = null,
            versionLabel = parsedSong.versionLabel ?: "audio-transcription",
            source = SongSource.IMPORTED,
            notationResourcePath = "import/${file.name}",
            noteFilterSummary = SongNoteFilterSummary.fromNotes(parsedSong.notes),
          )
        }
    require(songs.isNotEmpty()) { "No imported notation files were found in $notationDirectory" }
    outputFile.parentFile.mkdirs()
    outputFile.writeText(Json.encodeToString(songs))
  }
}
