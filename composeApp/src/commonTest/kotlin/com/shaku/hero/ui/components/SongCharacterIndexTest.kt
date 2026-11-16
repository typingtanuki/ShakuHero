package com.shaku.hero.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals

class SongCharacterIndexTest {
  @Test
  fun indexUsesDistinctTitleCharactersInListOrder() {
    val entries =
      buildSongCharacterIndex(
        listOf(
          SongIndexTarget("  さくら", 2),
          SongIndexTarget("Kojo No Tsuki", 3),
          SongIndexTarget("三谷", 4),
          SongIndexTarget("3rd song", 5),
          SongIndexTarget("Kokiriko", 6),
          SongIndexTarget("かごめ", 7),
          SongIndexTarget("   ", 8),
        ),
      )

    assertEquals(
      listOf(
        SongCharacterIndexEntry("さ", 2),
        SongCharacterIndexEntry("K", 3),
        SongCharacterIndexEntry("三", 4),
        SongCharacterIndexEntry("3", 5),
        SongCharacterIndexEntry("か", 7),
      ),
      entries,
    )
  }

  @Test
  fun repeatedInitialsJumpToTheFirstDisplayedItem() {
    val entries =
      buildSongCharacterIndex(
        listOf(
          SongIndexTarget("kojo", 8),
          SongIndexTarget("Kokiriko", 3),
          SongIndexTarget("kana", 4),
        ),
      )

    assertEquals(
      listOf(SongCharacterIndexEntry("K", 3)),
      entries,
    )
  }
}
