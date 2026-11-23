package com.shaku.hero.viewmodel

import com.shaku.hero.data.AudioAnnotationDraft
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiSong

internal data class AnnotationReviewSample(
  val number: Int,
  val title: String,
  val school: String,
  val startMs: Long,
  val endMs: Long,
  val clipSha256: String,
) {
  private val numberLabel = number.toString().padStart(2, '0')
  val id = "bad-transcription-review-$numberLabel"
  val recordingName = "annotation-review-$numberLabel"
  val titleWithRange = "Review $numberLabel/10 — $title · ${timestamp(startMs)}–${timestamp(endMs)}"
  val song =
    ShakuhachiSong(
      id = id,
      title = titleWithRange,
      notes = emptyList(),
      school = school,
      catalog = "Transcription review samples",
      history =
        "Audio excerpt $startMs–$endMs ms. Selected as a low-detector-support candidate; " +
          "review its generated notes against the audio. Detector support is not calibrated accuracy.",
    )

  fun newDraft(): AudioAnnotationDraft {
    val audioPath = "annotation-audio://$recordingName"
    return AudioAnnotationDraft(
      id = id,
      title = titleWithRange,
      audioPath = audioPath,
      sourceFingerprint = clipSha256,
      durationMs = 0L,
      leadingSilenceMs = 0L,
      generatedSongBpm = ANNOTATION_BPM,
      length = ShakuhachiLength.L_1_8,
      generatedEvents = emptyList(),
      reviewedEvents = emptyList(),
      pitchContour = emptyList(),
      updatedAtEpochMs = 0L,
      sourceAudioPath = audioPath,
    )
  }
}

internal val annotationReviewSamples =
  listOf(
    AnnotationReviewSample(
      number = 1,
      title = "Chōshi (Fudaiji)",
      school = "Chikuho-ryū; Fudaiji",
      startMs = 647_500L,
      endMs = 661_500L,
      clipSha256 = "045684da94b2632da88eadefabb1332ed5c6dc08104f0bb423202462876c62d2",
    ),
    AnnotationReviewSample(
      number = 2,
      title = "Miyagi Nagamochi Uta",
      school = "Min'yo",
      startMs = 175_500L,
      endMs = 189_500L,
      clipSha256 = "112da040a34f7053cb9ff15b964158feec0566c6cf90dbff9093fef0bca07006",
    ),
    AnnotationReviewSample(
      number = 3,
      title = "Oumano Oyako",
      school = "Min'yo",
      startMs = 27_000L,
      endMs = 41_000L,
      clipSha256 = "a2eec4fd5504777cb8fceb392b3496932dd591d3818567dfcabd1a26d09975cb",
    ),
    AnnotationReviewSample(
      number = 4,
      title = "Zangemon",
      school = "Myoan Shinpo-ryū",
      startMs = 413_500L,
      endMs = 427_500L,
      clipSha256 = "217b4f329cf12d6c60126ecc20f4e4c578960a9ff18233ea16f63d01f593daa8",
    ),
    AnnotationReviewSample(
      number = 5,
      title = "Shishi (Kimpū-ryū)",
      school = "Chikuho-ryū; Nezasa-ha / Kimpū-ryū",
      startMs = 112_500L,
      endMs = 126_500L,
      clipSha256 = "6e046c4c8e2f0bd0b82ab0a349feffb78521d1775d80f6043751f7c0e7a6c084",
    ),
    AnnotationReviewSample(
      number = 6,
      title = "Reibo (Seien-ryū)",
      school = "Seien-ryū",
      startMs = 127_500L,
      endMs = 141_500L,
      clipSha256 = "dc62424247955ee4511577c652410d7d876cc9072834cd14b32559c0059bb344",
    ),
    AnnotationReviewSample(
      number = 7,
      title = "Tamuke (Chikushinkai)",
      school = "Dokyoku / Chikushinkai",
      startMs = 383_500L,
      endMs = 397_500L,
      clipSha256 = "02b39ebeb31dbbdddb3e79a52d9ae25e4c60257e183c5f1ba552896cb97bb06f",
    ),
    AnnotationReviewSample(
      number = 8,
      title = "Showaraku",
      school = "Tozan-ryū",
      startMs = 0L,
      endMs = 10_000L,
      clipSha256 = "3115950cd60425aa3963b45979dcea76facf3023d45b7d1454ed60bf59f3bbd2",
    ),
    AnnotationReviewSample(
      number = 9,
      title = "Chōshi (Yamato)",
      school = "Chikuho-ryū",
      startMs = 105_500L,
      endMs = 119_500L,
      clipSha256 = "adc266558eedb07648896c4eefca16e0c533cb5a3cd8037baec1afeddb7b3ac3",
    ),
    AnnotationReviewSample(
      number = 10,
      title = "Chōshi (Fudaiji)",
      school = "Chikuho-ryū; Fudaiji",
      startMs = 143_000L,
      endMs = 157_000L,
      clipSha256 = "69633242a9253824aa5e277dd8cecac8d71f1ed42e9f078d9f483d37dbc46174",
    ),
  )

private fun timestamp(milliseconds: Long): String {
  val totalSeconds = milliseconds / 1000L
  return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}
