package com.shaku.hero.ui.components

import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.SongSource
import kotlin.test.Test
import kotlin.test.assertEquals

class SongSelectionFilterTest {
  @Test
  fun maximumStarFilterIncludesBoundaryAndLowerRatings() {
    val oneStar = ShakuhachiSong(id = "one", title = "One", notes = emptyList(), difficulty = 1)
    val threeStars = ShakuhachiSong(id = "three", title = "Three", notes = emptyList(), difficulty = 3)
    val fourStars = ShakuhachiSong(id = "four", title = "Four", notes = emptyList(), difficulty = 4)

    assertEquals(listOf(oneStar, threeStars), listOf(oneStar, threeStars, fourStars).filterByMaximumStars(3))
    assertEquals(listOf(oneStar, threeStars, fourStars), listOf(oneStar, threeStars, fourStars).filterByMaximumStars(5))
  }

  @Test
  fun importFilterIncludesEveryImportedCatalogSong() {
    val firstImport = ShakuhachiSong(id = "first-import", title = "First import", notes = emptyList(), source = SongSource.IMPORTED)
    val secondImport = ShakuhachiSong(id = "second-import", title = "Second import", notes = emptyList(), source = SongSource.IMPORTED)
    val bundledSong = ShakuhachiSong(id = "bundled", title = "Bundled", notes = emptyList(), source = SongSource.BUNDLED)

    assertEquals(
      listOf(firstImport, secondImport),
      listOf(firstImport, bundledSong, secondImport).filter { song -> SongSourceFilter.IMPORTED.includesCatalogSong(song) },
    )
  }
}
