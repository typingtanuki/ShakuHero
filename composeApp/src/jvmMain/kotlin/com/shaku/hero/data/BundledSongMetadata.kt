package com.shaku.hero.data

import java.io.File

private data class BundledSongMetadata(
  val englishTitle: String,
  val japaneseTitle: String,
  val catalog: String,
  val century: String,
  val artist: String?,
)

internal fun applyBundledSongMetadata(
  songs: List<ShakuhachiSong>,
  metadataFile: File,
): List<ShakuhachiSong> {
  val metadataByTitle = readMetadata(metadataFile).groupBy { baseTitle(it.englishTitle) }
  val songIndices = mutableMapOf<String, Int>()

  return songs.map { song ->
    val baseTitle = baseTitle(song.title)
    val metadataRows =
      metadataByTitle[baseTitle]
        ?: error("No bundled metadata found for song '${song.title}' in ${metadataFile.path}")
    val rowIndex = songIndices.getOrDefault(baseTitle, 0)
    songIndices[baseTitle] = rowIndex + 1
    val metadata = metadataRows[rowIndex.coerceAtMost(metadataRows.lastIndex)]
    val libraryMetadata =
      SongLibraryTaxonomy.normalizeMetadata(
        school = SongLibraryTaxonomy.schoolFromCatalog(metadata.catalog),
        catalog = metadata.catalog,
        artist = metadata.artist,
        century = metadata.century,
      )
    song.copy(
      title = metadata.englishTitle,
      japaneseTitle = metadata.japaneseTitle,
      catalog = libraryMetadata.catalog,
      school = libraryMetadata.school,
      century = metadata.century,
      artist = metadata.artist,
    )
  }
}

private fun readMetadata(file: File): List<BundledSongMetadata> {
  require(file.isFile) { "Bundled song metadata file not found: ${file.path}" }
  val lines = file.readLines()
  require(lines.isNotEmpty()) { "Bundled song metadata file is empty: ${file.path}" }

  val headers = parseCsvRow(lines.first())
  val englishTitleIndex = headers.indexOf("Title (English)")
  val japaneseTitleIndex = headers.indexOf("Title (Japanese)")
  val catalogIndex = headers.indexOf("Catalog")
  val centuryIndex = headers.indexOf("Century")
  val artistIndex = headers.indexOf("Artist / Composer")
  require(listOf(englishTitleIndex, japaneseTitleIndex, catalogIndex, centuryIndex, artistIndex).all { it >= 0 }) {
    "Bundled song metadata CSV is missing a required column: ${file.path}"
  }

  return lines.drop(1).filter { it.isNotBlank() }.mapIndexed { index, line ->
    val fields = parseCsvRow(line)
    require(fields.size == headers.size) {
      "Invalid metadata row ${index + 2} in ${file.path}: expected ${headers.size} columns, found ${fields.size}"
    }
    val artistValue = fields[artistIndex].trim()
    BundledSongMetadata(
      englishTitle = fields[englishTitleIndex].trim(),
      japaneseTitle = fields[japaneseTitleIndex].trim(),
      catalog = fields[catalogIndex].trim(),
      century = fields[centuryIndex].trim(),
      artist = artistValue.takeIf { it.isNotEmpty() && !it.equals("Unknown", ignoreCase = true) },
    )
  }
}

private fun parseCsvRow(line: String): List<String> {
  val fields = mutableListOf<String>()
  val field = StringBuilder()
  var quoted = false
  var index = 0

  while (index < line.length) {
    val character = line[index]
    when {
      character == '"' && quoted && index + 1 < line.length && line[index + 1] == '"' -> {
        field.append('"')
        index++
      }

      character == '"' -> quoted = !quoted
      character == ',' && !quoted -> {
        fields.add(field.toString())
        field.setLength(0)
      }

      else -> field.append(character)
    }
    index++
  }

  require(!quoted) { "Unclosed quoted value in metadata row" }
  fields.add(field.toString())
  return fields
}

private fun baseTitle(title: String): String =
  title
    .substringBefore(" - ")
    .replace(Regex("\\s+\\d+$"), "")
    .trim()
    .lowercase()
