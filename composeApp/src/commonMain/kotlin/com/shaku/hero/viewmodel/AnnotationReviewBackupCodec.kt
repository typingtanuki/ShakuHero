package com.shaku.hero.viewmodel

import com.shaku.hero.audio.PitchContourPoint
import com.shaku.hero.data.AnnotationDraftEvent
import com.shaku.hero.data.AudioChannelSelection
import com.shaku.hero.data.ShakuhachiLength
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class AnnotationReviewBackup(
  val version: Int,
  val sourceFingerprint: String,
  val durationMs: Long,
  val leadingSilenceMs: Long,
  val generatedSongBpm: Int,
  val length: ShakuhachiLength,
  val generatedEvents: List<AnnotationDraftEvent>,
  val reviewedEvents: List<AnnotationDraftEvent>,
  val pitchContour: List<PitchContourPoint>,
  val sourceAudioBpm: Int?,
  val sourceTempoConfidence: Float?,
  val audioChannelSelection: AudioChannelSelection = AudioChannelSelection.MIX,
)

internal object AnnotationReviewBackupCodec {
  private const val VERSION = 1
  private const val HEADER = "SHAKU_REVIEW_BACKUP\t$VERSION"
  private val json = Json { encodeDefaults = true }

  fun format(backup: AnnotationReviewBackup): String {
    validate(backup)
    return "$HEADER\n${json.encodeToString(backup)}"
  }

  fun parse(text: String): AnnotationReviewBackup {
    val headerEnd = text.indexOf('\n')
    require(headerEnd > 0 && text.substring(0, headerEnd).removeSuffix("\r") == HEADER) {
      "Unsupported review backup version."
    }
    val backup =
      try {
        json.decodeFromString<AnnotationReviewBackup>(text.substring(headerEnd + 1))
      } catch (exception: Exception) {
        throw IllegalArgumentException("Review backup data is invalid.", exception)
      }
    validate(backup)
    return backup
  }

  private fun validate(backup: AnnotationReviewBackup) {
    require(backup.version == VERSION) { "Unsupported review backup version." }
    require(
      backup.sourceFingerprint.length == 64 &&
        backup.sourceFingerprint.all { character ->
          character in '0'..'9' || character in 'a'..'f'
        },
    ) {
      "Review backup has an invalid source fingerprint."
    }
    require(backup.durationMs > 0L) { "Review backup has an invalid recording duration." }
    require(backup.leadingSilenceMs in 0L..backup.durationMs) { "Review backup has invalid leading silence." }
    require(backup.generatedSongBpm in ANNOTATION_MIN_BPM..ANNOTATION_MAX_BPM) {
      "Review backup has an invalid generated tempo."
    }
    validateEvents(backup.generatedEvents, backup.durationMs)
    validateEvents(backup.reviewedEvents, backup.durationMs)
  }

  private fun validateEvents(
    events: List<AnnotationDraftEvent>,
    durationMs: Long,
  ) {
    require(events.all { event -> event.startMs >= 0L && event.endMs > event.startMs && event.endMs <= durationMs }) {
      "Review backup contains event times outside the recording."
    }
    require(events.zipWithNext().all { pair -> pair.first.endMs <= pair.second.startMs }) {
      "Review backup events must be ordered and must not overlap."
    }
  }
}
