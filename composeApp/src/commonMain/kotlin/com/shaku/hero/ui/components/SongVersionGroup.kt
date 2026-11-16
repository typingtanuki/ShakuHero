package com.shaku.hero.ui.components

import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.SongFilterCategory
import com.shaku.hero.data.SongLibraryTaxonomy

internal data class SongVersionGroup(
  val title: String,
  val versions: List<ShakuhachiSong>,
  val lowestDifficulty: Int = versions.minOf { it.difficulty },
)

internal fun ShakuhachiSong.matchesSongCategories(selectedCategories: Set<SongFilterCategory>): Boolean =
  selectedCategories.isEmpty() || SongLibraryTaxonomy.category(school, catalog, artist, century) in selectedCategories

internal fun groupSongsByTitle(songs: List<ShakuhachiSong>): List<SongVersionGroup> =
  songs
    .groupBy { it.title }
    .map { (title, versions) -> SongVersionGroup(title, versions) }
