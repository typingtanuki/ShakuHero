package com.shaku.hero.ui.components

import com.shaku.hero.data.ShakuhachiSong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SongVersionGroupTest {
  @Test
  fun groupsSameTitlesAndUsesLowestDifficulty() {
    val first = ShakuhachiSong(id = "version-1", title = "Song", notes = emptyList(), difficulty = 4)
    val second = ShakuhachiSong(id = "version-2", title = "Song", notes = emptyList(), difficulty = 2)
    val other = ShakuhachiSong(id = "other", title = "Other", notes = emptyList(), difficulty = 3)

    val groups = groupSongsByTitle(listOf(first, second, other))

    assertEquals(2, groups.size)
    assertEquals("Song", groups[0].title)
    assertEquals(listOf(first, second), groups[0].versions)
    assertEquals(2, groups[0].lowestDifficulty)

    val filteredGroup = groups[0].copy(versions = listOf(first))
    assertEquals(2, filteredGroup.lowestDifficulty)
    assertEquals("Other", groups[1].title)
    assertEquals(3, groups[1].lowestDifficulty)
  }

  @Test
  fun facetFiltersCombineCatalogAndSchoolSelections() {
    val kinkoSong =
      ShakuhachiSong(
        id = "kinko",
        title = "Honkyoku",
        notes = emptyList(),
        catalog = "Kinko collection",
        school = "Kinko-ryū",
      )
    val folkSong =
      ShakuhachiSong(
        id = "folk",
        title = "Folk song",
        notes = emptyList(),
        catalog = "Folk collection",
      )

    assertTrue(kinkoSong.matchesSongFacetFilters(setOf("Kinko collection", "Folk collection"), setOf("Kinko-ryū")))
    assertFalse(folkSong.matchesSongFacetFilters(setOf("Kinko collection", "Folk collection"), setOf("Kinko-ryū")))
    assertTrue(folkSong.matchesSongFacetFilters(emptySet(), emptySet()))
  }
}
