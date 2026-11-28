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
        "bad-transcription-review-04",
        "bad-transcription-review-05",
        "bad-transcription-review-06",
        "bad-transcription-review-07",
        "bad-transcription-review-08",
        "bad-transcription-review-09",
        "bad-transcription-review-10",
        "bad-transcription-review-11",
        "bad-transcription-review-12",
        "bad-transcription-review-13",
        "bad-transcription-review-14",
        "bad-transcription-review-15",
        "bad-transcription-review-16",
        "bad-transcription-review-17",
        "bad-transcription-review-18",
        "bad-transcription-review-19",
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
    assertEquals((4..19).toList(), annotationReviewSamples.map { sample -> sample.number })
    assertEquals(
      listOf(
        "bad/Shishi_4.txt",
        "bad/Reibo_2.txt",
        "bad/Tamuke.txt",
        "bad/Showaraku.txt",
        "bad/San'ya_9.txt",
        "bad/Umibe no Yubae.txt",
        "bad/Chōshi (Yamato).txt",
        "Bundled GOT score: Shadows in the Fog",
        "Bundled GOT score: The Sun's Warm Embrace",
        "Bundled GOT score: Shadows in the Fog",
        "Known-length lesson label: RO, TSU, RE, CHI, RI",
        "Kojo No Tsuki.mid",
        "Sound-model transcription regression",
        "Bundled GOT score: Shadows in the Fog",
        "Bundled GOT score: Shadows in the Fog",
        "Bundled GOT score: Shadows in the Fog",
      ),
      annotationReviewSamples.map { sample -> sample.notationFile },
    )

    assertEquals(
      "REIROH scale — voice/music intro",
      annotationReviewSamples.first { sample -> sample.number == 14 }.title,
    )

    assertEquals(
      "Kojo no Tsuki — human timing review",
      annotationReviewSamples.first { sample -> sample.number == 15 }.title,
    )
    assertEquals(
      listOf(
        "Chikuho-ryū-Nezasa-ha-Kimpū-ryū-根笹派-錦風流-Shishi__youtube-peuSuCcRXPY.opus",
        "Seien-ryū-Reibo-Seien_Ryu__youtube-fWR_g04K4h4.m4a",
        "Dokyoku-Chikushinkai-Tamuke__youtube-hfM3EllRH6I.opus",
        "Tozan-ryū-都山流-Showaraku__youtube-aUNhB2tQTzU.opus",
        "Seien-ryū-San-ya-Seien_Ryu__youtube-qXNwGOW7HQk.opus",
        "Tozan-ryū-都山流-Umibe_no_Yubae__youtube-vU5erCl9i-k.opus",
        "Chikuho-ryū-Chōshi-Yamato__youtube-DB5Ta348HG8.opus",
        "media/test_data/GOT-Shadows-In-The-Fog.wav",
        "media/test_data/GOT-The-Suns-Warm-Embrace.wav",
        "media/test_data/GOT-Shadows-In-The-Fog.wav",
        "media/test_data/shakuhachi-basic-notes-1.8/basic-scale-passage.wav",
        "media/kojo_no_tsuki.mp3",
        "media/test_data/AzumaKomoriuta.wav",
        "media/test_data/GOT-Shadows-In-The-Fog.wav",
        "media/test_data/GOT-Shadows-In-The-Fog.wav",
        "media/test_data/GOT-Shadows-In-The-Fog.wav",
      ),
      annotationReviewSamples.map { sample -> sample.sourceFile },
    )
    assertEquals(
      List(7) { "shakuhachi solo" } + List(9) { "transcription regression fixture" },
      annotationReviewSamples.map { sample -> sample.sourceLabel },
    )
    assertEquals(
      listOf(0.533f, 0.548f, 0.557f, 0.611f, 0.620f, 0.633f, 0.644f) + List<Float?>(9) { null },
      annotationReviewSamples.map { sample -> sample.manifestConfidence },
    )
    assertEquals(
      listOf(
        112_500L to 126_500L,
        127_500L to 141_500L,
        383_500L to 397_500L,
        0L to 10_000L,
        293_000L to 307_000L,
        183_000L to 197_000L,
        105_500L to 119_500L,
        76_805L to 90_805L,
        36_785L to 50_785L,
        382L to 14_382L,
        0L to 6_400L,
        41_868L to 55_868L,
        678L to 14_678L,
        87_500L to 101_500L,
        101_000L to 115_000L,
        109_134L to 123_134L,
      ),
      annotationReviewSamples.map { sample -> sample.startMs to sample.endMs },
    )
    assertEquals(
      listOf(
        116_500L to 122_500L,
        131_500L to 137_500L,
        387_500L to 393_500L,
        0L to 6_000L,
        297_000L to 303_000L,
        187_000L to 193_000L,
        109_500L to 115_500L,
        80_805L to 86_805L,
        40_785L to 46_785L,
        4_382L to 10_382L,
        0L to 2_275L,
        45_868L to 51_868L,
        4_678L to 10_678L,
        91_500L to 97_500L,
        105_000L to 111_000L,
        113_134L to 119_134L,
      ),
      annotationReviewSamples.map { sample -> sample.focusStartMs to sample.focusEndMs },
    )
    assertEquals(9, annotationReviewSamples.count { sample -> sample.reviewReason != null })
    assertTrue(annotationReviewSamples.all { sample -> sample.clipSha256.length == 64 })
  }
}
