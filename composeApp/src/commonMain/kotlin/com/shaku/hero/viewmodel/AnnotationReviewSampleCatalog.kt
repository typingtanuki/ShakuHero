package com.shaku.hero.viewmodel

import com.shaku.hero.data.AudioAnnotationDraft
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiSong

internal data class AnnotationReviewSample(
  val number: Int,
  val title: String,
  val school: String,
  val sourceFile: String,
  val notationFile: String,
  val sourceLabel: String,
  val manifestConfidence: Float,
  val startMs: Long,
  val endMs: Long,
  val focusStartMs: Long,
  val focusEndMs: Long,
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
        "Source: $sourceFile ($sourceLabel); reference: $notationFile. " +
          "Manifest confidence $manifestConfidence is a ranking, not an accuracy score. " +
          "Review source $focusStartMs–$focusEndMs ms; this excerpt includes up to four seconds of context " +
          "on either side. Detector support is a review hint, not calibrated accuracy.",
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
      title = "Chōshi (Myoan Shinpo-ryū)",
      school = "Myoan Shinpo-ryū",
      sourceFile = "Myoan_Shinpo-ryū-Chōshi-Myoan_Shinpo_Ryu__youtube-yHXT4eAVMu0.opus",
      notationFile = "bad/Chōshi_5.txt",
      sourceLabel = "shakuhachi solo",
      manifestConfidence = 0.490f,
      startMs = 261_300L,
      endMs = 275_300L,
      focusStartMs = 265_300L,
      focusEndMs = 271_300L,
      clipSha256 = "a316ab94f4c8ccb9e8f4f20a1e80d21fd01968c8c92bd020f2a94ef30803c8b9",
    ),
    AnnotationReviewSample(
      number = 2,
      title = "Oumano Oyako",
      school = "Min'yo",
      sourceFile = "Min-yo-Oumano_Oyako__youtube-N66IM4siRuo.opus",
      notationFile = "bad/Oumano Oyako_2.txt",
      sourceLabel = "shakuhachi solo",
      manifestConfidence = 0.495f,
      startMs = 27_000L,
      endMs = 41_000L,
      focusStartMs = 31_000L,
      focusEndMs = 37_000L,
      clipSha256 = "a2eec4fd5504777cb8fceb392b3496932dd591d3818567dfcabd1a26d09975cb",
    ),
    AnnotationReviewSample(
      number = 3,
      title = "Zangemon",
      school = "Myoan Shinpo-ryū",
      sourceFile = "Myoan_Shinpo-ryū-Zangemon__youtube-LadTWb7clX0.opus",
      notationFile = "bad/Zangemon.txt",
      sourceLabel = "shakuhachi solo",
      manifestConfidence = 0.518f,
      startMs = 413_500L,
      endMs = 427_500L,
      focusStartMs = 417_500L,
      focusEndMs = 423_500L,
      clipSha256 = "217b4f329cf12d6c60126ecc20f4e4c578960a9ff18233ea16f63d01f593daa8",
    ),
    AnnotationReviewSample(
      number = 4,
      title = "Shishi (Kimpū-ryū)",
      school = "Chikuho-ryū; Nezasa-ha / Kimpū-ryū",
      sourceFile = "Chikuho-ryū-Nezasa-ha-Kimpū-ryū-根笹派-錦風流-Shishi__youtube-peuSuCcRXPY.opus",
      notationFile = "bad/Shishi_4.txt",
      sourceLabel = "shakuhachi solo",
      manifestConfidence = 0.533f,
      startMs = 112_500L,
      endMs = 126_500L,
      focusStartMs = 116_500L,
      focusEndMs = 122_500L,
      clipSha256 = "6e046c4c8e2f0bd0b82ab0a349feffb78521d1775d80f6043751f7c0e7a6c084",
    ),
    AnnotationReviewSample(
      number = 5,
      title = "Reibo (Seien-ryū)",
      school = "Seien-ryū",
      sourceFile = "Seien-ryū-Reibo-Seien_Ryu__youtube-fWR_g04K4h4.m4a",
      notationFile = "bad/Reibo_2.txt",
      sourceLabel = "shakuhachi solo",
      manifestConfidence = 0.548f,
      startMs = 127_500L,
      endMs = 141_500L,
      focusStartMs = 131_500L,
      focusEndMs = 137_500L,
      clipSha256 = "dc62424247955ee4511577c652410d7d876cc9072834cd14b32559c0059bb344",
    ),
    AnnotationReviewSample(
      number = 6,
      title = "Tamuke (Chikushinkai)",
      school = "Dokyoku / Chikushinkai",
      sourceFile = "Dokyoku-Chikushinkai-Tamuke__youtube-hfM3EllRH6I.opus",
      notationFile = "bad/Tamuke.txt",
      sourceLabel = "shakuhachi solo",
      manifestConfidence = 0.557f,
      startMs = 383_500L,
      endMs = 397_500L,
      focusStartMs = 387_500L,
      focusEndMs = 393_500L,
      clipSha256 = "02b39ebeb31dbbdddb3e79a52d9ae25e4c60257e183c5f1ba552896cb97bb06f",
    ),
    AnnotationReviewSample(
      number = 7,
      title = "Showaraku",
      school = "Tozan-ryū",
      sourceFile = "Tozan-ryū-都山流-Showaraku__youtube-aUNhB2tQTzU.opus",
      notationFile = "bad/Showaraku.txt",
      sourceLabel = "shakuhachi solo",
      manifestConfidence = 0.611f,
      startMs = 0L,
      endMs = 10_000L,
      focusStartMs = 0L,
      focusEndMs = 6_000L,
      clipSha256 = "3115950cd60425aa3963b45979dcea76facf3023d45b7d1454ed60bf59f3bbd2",
    ),
    AnnotationReviewSample(
      number = 8,
      title = "San'ya (Seien-ryū)",
      school = "Seien-ryū",
      sourceFile = "Seien-ryū-San-ya-Seien_Ryu__youtube-qXNwGOW7HQk.opus",
      notationFile = "bad/San'ya_9.txt",
      sourceLabel = "shakuhachi solo",
      manifestConfidence = 0.620f,
      startMs = 293_000L,
      endMs = 307_000L,
      focusStartMs = 297_000L,
      focusEndMs = 303_000L,
      clipSha256 = "996712463ea52ab8738ed590af540d0f2695c4d67a50cadfa03c6a65e95d8631",
    ),
    AnnotationReviewSample(
      number = 9,
      title = "Umibe no Yubae",
      school = "Tozan-ryū",
      sourceFile = "Tozan-ryū-都山流-Umibe_no_Yubae__youtube-vU5erCl9i-k.opus",
      notationFile = "bad/Umibe no Yubae.txt",
      sourceLabel = "shakuhachi solo",
      manifestConfidence = 0.633f,
      startMs = 183_000L,
      endMs = 197_000L,
      focusStartMs = 187_000L,
      focusEndMs = 193_000L,
      clipSha256 = "9e9060ca207194431e4ff26d690a3d34e5c52fff4d0cb3b65414e89585be0025",
    ),
    AnnotationReviewSample(
      number = 10,
      title = "Chōshi (Yamato)",
      school = "Chikuho-ryū",
      sourceFile = "Chikuho-ryū-Chōshi-Yamato__youtube-DB5Ta348HG8.opus",
      notationFile = "bad/Chōshi (Yamato).txt",
      sourceLabel = "shakuhachi solo",
      manifestConfidence = 0.644f,
      startMs = 105_500L,
      endMs = 119_500L,
      focusStartMs = 109_500L,
      focusEndMs = 115_500L,
      clipSha256 = "adc266558eedb07648896c4eefca16e0c533cb5a3cd8037baec1afeddb7b3ac3",
    ),
  )

private fun timestamp(milliseconds: Long): String {
  val totalSeconds = milliseconds / 1000L
  return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}
