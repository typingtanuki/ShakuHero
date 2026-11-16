package com.shaku.hero.ui.components

import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.SongFilterCategory
import com.shaku.hero.data.SongLibraryTaxonomy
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
  fun catalogAndSchoolMetadataMapIntoOneFilterWithFineSchoolLabels() {
    val minyo = ShakuhachiSong(id = "minyo", title = "Folk song", notes = emptyList(), school = "Min'yo", catalog = "Min'yo")
    val folk = ShakuhachiSong(id = "folk", title = "Folk collection", notes = emptyList(), catalog = "Folk collection")
    val modern = ShakuhachiSong(id = "modern", title = "Modern", notes = emptyList(), catalog = "Japanese Popular Music Collection")
    val chikuho = ShakuhachiSong(id = "chikuho", title = "Chikuho", notes = emptyList(), school = "Chikuho-ryū (KSK)")
    val kinko = ShakuhachiSong(id = "kinko", title = "Kinko", notes = emptyList(), school = "Kinko-ryū (Seien-ha)")
    val myoan = ShakuhachiSong(id = "myoan", title = "Myoan", notes = emptyList(), school = "Myōan-ryū")
    val tozan = ShakuhachiSong(id = "tozan", title = "Tozan", notes = emptyList(), school = "Tozan-ryū")
    val other = ShakuhachiSong(id = "other", title = "Shakuhachi", notes = emptyList(), catalog = "Shakuhachi")
    val folkFromArtist =
      ShakuhachiSong(
        id = "folk-artist",
        title = "Folk song from anthology",
        notes = emptyList(),
        catalog = "Japanese Popular Music Collection",
        artist = "Kōsaku Yamada / Min'yō",
      )
    val traditionalCollection =
      ShakuhachiSong(
        id = "traditional-collection",
        title = "Traditional collection entry",
        notes = emptyList(),
        catalog = "Japanese Popular Music Collection",
        century = "19th century (Edo / Meiji period)",
        artist = "Traditional / Anonymous",
      )
    val modernCollection =
      ShakuhachiSong(
        id = "modern-collection",
        title = "Modern collection entry",
        notes = emptyList(),
        catalog = "Japanese Popular Music Collection",
        century = "20th century (1901)",
        artist = "Rentarō Taki",
      )
    val unclassified = ShakuhachiSong(id = "unclassified", title = "Unclassified", notes = emptyList())

    assertEquals(
      listOf("Folk songs", "Modern", "Chikuho", "Kinko", "Myoan", "Tozan", "Other"),
      SongFilterCategory.entries.map { category -> category.label },
    )
    assertTrue(minyo.matchesSongCategories(setOf(SongFilterCategory.FOLK_SONGS)))
    assertTrue(folk.matchesSongCategories(setOf(SongFilterCategory.FOLK_SONGS)))
    assertTrue(modern.matchesSongCategories(setOf(SongFilterCategory.MODERN)))
    assertTrue(traditionalCollection.matchesSongCategories(setOf(SongFilterCategory.FOLK_SONGS)))
    assertTrue(modernCollection.matchesSongCategories(setOf(SongFilterCategory.MODERN)))
    assertEquals(
      "Folk songs",
      SongLibraryTaxonomy.listLabel(
        traditionalCollection.school,
        traditionalCollection.catalog,
        traditionalCollection.artist,
        traditionalCollection.century,
      ),
    )
    assertTrue(folkFromArtist.matchesSongCategories(setOf(SongFilterCategory.FOLK_SONGS)))
    assertEquals("Folk songs", SongLibraryTaxonomy.listLabel(null, folkFromArtist.catalog, folkFromArtist.artist))
    assertTrue(chikuho.matchesSongCategories(setOf(SongFilterCategory.CHIKUHO)))
    assertTrue(kinko.matchesSongCategories(setOf(SongFilterCategory.KINKO)))
    assertTrue(myoan.matchesSongCategories(setOf(SongFilterCategory.MYOAN)))
    assertTrue(tozan.matchesSongCategories(setOf(SongFilterCategory.TOZAN)))
    assertTrue(other.matchesSongCategories(setOf(SongFilterCategory.OTHER)))
    assertTrue(unclassified.matchesSongCategories(setOf(SongFilterCategory.OTHER)))
    assertTrue(minyo.matchesSongCategories(setOf(SongFilterCategory.KINKO, SongFilterCategory.FOLK_SONGS)))
    assertFalse(minyo.matchesSongCategories(setOf(SongFilterCategory.MODERN)))
    assertTrue(unclassified.matchesSongCategories(emptySet()))
  }

  @Test
  fun songRowsPreferSchoolAndShowOnlyNormalizedCatalogFallbacks() {
    assertEquals("Folk songs", SongLibraryTaxonomy.listLabel("Min'yo", null))
    assertEquals("Kinko-ryū (Seien-ha)", SongLibraryTaxonomy.listLabel("Kinko-ryū (Seien-ha)", "Kinko Honkyoku"))
    assertEquals("Modern", SongLibraryTaxonomy.listLabel(null, "Modern Instrumental Arrangements"))
    assertEquals("Shakuhachi", SongLibraryTaxonomy.listLabel(null, "Unknown legacy catalog"))
    assertEquals(null, SongLibraryTaxonomy.listLabel(null, null))
    assertEquals("Kinko-ryū", SongLibraryTaxonomy.schoolFromCatalog("Kinko-ryū Honkyoku"))
    assertEquals(null, SongLibraryTaxonomy.schoolFromCatalog("Min'yo"))
  }
}
