package com.shaku.hero.data

import kotlin.random.Random

data class SavedSongLoadIssue(
  val fileName: String,
  val rawContent: String?,
)

data class SavedSongLoadResult(
  val songs: List<ShakuhachiSong>,
  val issues: List<SavedSongLoadIssue>,
)

interface SavedSongStorage {
  fun load(): List<ShakuhachiSong>

  fun loadWithIssues(): SavedSongLoadResult = SavedSongLoadResult(load(), emptyList())

  fun save(song: ShakuhachiSong)

  fun delete(songId: String)
}

internal fun newSavedSongId(): String = "saved_${Random.nextLong().toString(16).replace('-', 'n')}"
