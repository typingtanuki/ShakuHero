package com.shaku.hero.viewmodel

import com.shaku.hero.data.ShakuhachiSong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AnnotationRecordingCatalogTest {
  @Test
  fun exposesTaizanAndReviewRecordingsAlongsideTheGotCatalog() {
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
        "bad-transcription-review-01",
        "bad-transcription-review-02",
        "bad-transcription-review-03",
        "bad-transcription-review-04",
        "bad-transcription-review-05",
        "bad-transcription-review-06",
        "bad-transcription-review-07",
        "bad-transcription-review-08",
        "bad-transcription-review-09",
        "bad-transcription-review-10",
      ),
      songs.map { song -> song.id },
    )
    assertEquals(
      listOf("San-ya (Taizan-ha)", "Asuka Reibo (Taizan-ha)", "Taki Ochi (Taizan-ha)"),
      songs.subList(3, 6).map { song -> song.title },
    )
  }

  @Test
  fun reviewSamplesExposeTimeRangesAndStableClipFingerprints() {
    assertEquals((1..10).toList(), annotationReviewSamples.map { sample -> sample.number })
    assertEquals(
      listOf(
        647_500L to 661_500L,
        175_500L to 189_500L,
        27_000L to 41_000L,
        413_500L to 427_500L,
        112_500L to 126_500L,
        127_500L to 141_500L,
        383_500L to 397_500L,
        0L to 10_000L,
        105_500L to 119_500L,
        143_000L to 157_000L,
      ),
      annotationReviewSamples.map { sample -> sample.startMs to sample.endMs },
    )
    assertTrue(annotationReviewSamples.all { sample -> sample.clipSha256.length == 64 })
  }
}
