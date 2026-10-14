package com.shaku.hero.data

class InMemorySavedSongStorage : SavedSongStorage {
  private val songs = mutableListOf<ShakuhachiSong>()

  override fun load(): List<ShakuhachiSong> = songs.toList()

  override fun save(song: ShakuhachiSong) {
    songs.add(song)
  }

  override fun delete(songId: String) {
    songs.removeAll { it.id == songId }
  }
}
