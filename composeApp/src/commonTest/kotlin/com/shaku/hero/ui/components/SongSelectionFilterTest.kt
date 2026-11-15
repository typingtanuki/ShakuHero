package com.shaku.hero.ui.components

import com.shaku.hero.data.ShakuhachiSong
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
}
