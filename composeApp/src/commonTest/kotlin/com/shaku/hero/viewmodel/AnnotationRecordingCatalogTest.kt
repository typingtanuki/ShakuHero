package com.shaku.hero.viewmodel

import com.shaku.hero.data.ShakuhachiSong
import kotlin.test.Test
import kotlin.test.assertEquals

class AnnotationRecordingCatalogTest {
  @Test
  fun exposesThreeTaizanHaRecordingsAlongsideTheExistingGotCatalog() {
    val songs =
      annotationSongsFor(
        listOf(
          ShakuhachiSong(id = "lament-of-the-storm", title = "Lament", notes = emptyList()),
          ShakuhachiSong(id = "shadows-in-the-fog", title = "Shadows", notes = emptyList()),
          ShakuhachiSong(id = "sun-warm-embrace", title = "Sun", notes = emptyList()),
          ShakuhachiSong(id = "unrelated-song", title = "Unrelated", notes = emptyList()),
        ),
      )

    assertEquals(
      listOf(
        "lament-of-the-storm",
        "shadows-in-the-fog",
        "sun-warm-embrace",
        "taizan-ha-san-ya",
        "taizan-ha-asuka-reibo",
        "taizan-ha-taki-ochi",
      ),
      songs.map { song -> song.id },
    )
    assertEquals(
      listOf("San-ya (Taizan-ha)", "Asuka Reibo (Taizan-ha)", "Taki Ochi (Taizan-ha)"),
      songs.takeLast(3).map { song -> song.title },
    )
  }
}
