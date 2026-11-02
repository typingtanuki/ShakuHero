package com.shaku.hero.ui.components

import com.shaku.hero.data.ShakuhachiSong

internal data class SongVersionGroup(
  val title: String,
  val versions: List<ShakuhachiSong>,
) {
  val lowestDifficulty: Int = versions.minOf { it.difficulty }
}

internal fun groupSongsByTitle(songs: List<ShakuhachiSong>): List<SongVersionGroup> =
  songs
    .groupBy { it.title }
    .map { (title, versions) -> SongVersionGroup(title, versions) }
