package com.shaku.hero.data

import kotlin.random.Random

interface SavedSongStorage {
  fun load(): List<ShakuhachiSong>

  fun save(song: ShakuhachiSong)

  fun delete(songId: String)
}

internal fun newSavedSongId(): String = "saved_${Random.nextLong().toString(16).replace('-', 'n')}"
