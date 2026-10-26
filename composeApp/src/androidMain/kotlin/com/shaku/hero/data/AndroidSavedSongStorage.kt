package com.shaku.hero.data

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

class AndroidSavedSongStorage(
  context: Context,
) : SavedSongStorage {
  private val directory = File(context.filesDir, "saved-songs")

  override fun load(): List<ShakuhachiSong> = loadWithIssues().songs

  override fun loadWithIssues(): SavedSongLoadResult {
    val songs = mutableListOf<ShakuhachiSong>()
    val issues = mutableListOf<SavedSongLoadIssue>()
    directory.listFiles { file -> file.isFile && file.extension == "json" }.orEmpty().forEach { file ->
      val content =
        try {
          file.readText()
        } catch (_: Exception) {
          issues += SavedSongLoadIssue(file.name, null, SavedSongLoadIssueType.READ_ERROR)
          return@forEach
        }
      try {
        songs += Json.decodeFromString<ShakuhachiSong>(content)
      } catch (_: Exception) {
        issues += SavedSongLoadIssue(file.name, content)
      }
    }
    return SavedSongLoadResult(songs.sortedBy { it.title.lowercase() }, issues.sortedBy { it.fileName })
  }

  override fun save(song: ShakuhachiSong) {
    require(song.id.isSafeStorageId())
    if (!directory.exists() && !directory.mkdirs()) throw IOException("Could not create saved-song storage.")
    val destination = File(directory, "${song.id}.json")
    if (destination.exists()) throw IOException("A saved song with this ID already exists.")
    val temporary = File(directory, "${song.id}.json.tmp")
    try {
      temporary.writeText(Json.encodeToString(song))
      if (!temporary.renameTo(destination)) throw IOException("Could not finish saving the song.")
    } catch (e: Exception) {
      temporary.delete()
      throw e
    }
  }

  override fun delete(songId: String) {
    require(songId.isSafeStorageId())
    val file = File(directory, "$songId.json")
    if (file.exists() && !file.delete()) throw IOException("Could not delete the saved song.")
  }
}

private fun String.isSafeStorageId(): Boolean = isNotBlank() && all { it.isLetterOrDigit() || it == '_' || it == '-' }
