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
  fun reviewSamplesMatchCurrentSoloSourcePairsAndKeepTheirReviewWindows() {
    assertEquals((1..10).toList(), annotationReviewSamples.map { sample -> sample.number })
    assertEquals(
      listOf(
        "bad/Chōshi_5.txt",
        "bad/Oumano Oyako_2.txt",
        "bad/Zangemon.txt",
        "bad/Shishi_4.txt",
        "bad/Reibo_2.txt",
        "bad/Tamuke.txt",
        "bad/Showaraku.txt",
        "bad/San'ya_9.txt",
        "bad/Umibe no Yubae.txt",
        "bad/Chōshi (Yamato).txt",
      ),
      annotationReviewSamples.map { sample -> sample.notationFile },
    )
    assertEquals(
      listOf(
        "Myoan_Shinpo-ryū-Chōshi-Myoan_Shinpo_Ryu__youtube-yHXT4eAVMu0.opus",
        "Min-yo-Oumano_Oyako__youtube-N66IM4siRuo.opus",
        "Myoan_Shinpo-ryū-Zangemon__youtube-LadTWb7clX0.opus",
        "Chikuho-ryū-Nezasa-ha-Kimpū-ryū-根笹派-錦風流-Shishi__youtube-peuSuCcRXPY.opus",
        "Seien-ryū-Reibo-Seien_Ryu__youtube-fWR_g04K4h4.m4a",
        "Dokyoku-Chikushinkai-Tamuke__youtube-hfM3EllRH6I.opus",
        "Tozan-ryū-都山流-Showaraku__youtube-aUNhB2tQTzU.opus",
        "Seien-ryū-San-ya-Seien_Ryu__youtube-qXNwGOW7HQk.opus",
        "Tozan-ryū-都山流-Umibe_no_Yubae__youtube-vU5erCl9i-k.opus",
        "Chikuho-ryū-Chōshi-Yamato__youtube-DB5Ta348HG8.opus",
      ),
      annotationReviewSamples.map { sample -> sample.sourceFile },
    )
    assertEquals(
      List(10) { "shakuhachi solo" },
      annotationReviewSamples.map { sample -> sample.sourceLabel },
    )
    assertEquals(
      listOf(0.490f, 0.495f, 0.518f, 0.533f, 0.548f, 0.557f, 0.611f, 0.620f, 0.633f, 0.644f),
      annotationReviewSamples.map { sample -> sample.manifestConfidence },
    )
    assertEquals(
      listOf(
        261_300L to 275_300L,
        27_000L to 41_000L,
        413_500L to 427_500L,
        112_500L to 126_500L,
        127_500L to 141_500L,
        383_500L to 397_500L,
        0L to 10_000L,
        293_000L to 307_000L,
        183_000L to 197_000L,
        105_500L to 119_500L,
      ),
      annotationReviewSamples.map { sample -> sample.startMs to sample.endMs },
    )
    assertEquals(
      listOf(
        265_300L to 271_300L,
        31_000L to 37_000L,
        417_500L to 423_500L,
        116_500L to 122_500L,
        131_500L to 137_500L,
        387_500L to 393_500L,
        0L to 6_000L,
        297_000L to 303_000L,
        187_000L to 193_000L,
        109_500L to 115_500L,
      ),
      annotationReviewSamples.map { sample -> sample.focusStartMs to sample.focusEndMs },
    )
    assertTrue(annotationReviewSamples.all { sample -> sample.clipSha256.length == 64 })
  }
}
