package com.shaku.hero.data

import com.shaku.hero.audio.AcousticPitchEstimate
import com.shaku.hero.audio.AudioImportPreprocessingReport
import com.shaku.hero.audio.PitchContourPoint
import com.shaku.hero.audio.TranscriptionLengthMode
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class AnnotationReviewDecision {
  CONFIRMED,
  DEFERRED,
  CORRECTED,
}

@Serializable
data class AnnotationDraftEvent(
  val startMs: Long,
  val endMs: Long,
  val note: ShakuhachiNoteWithRegister?,
  val acousticPitchEstimate: AcousticPitchEstimate? = null,
  val reviewDecision: AnnotationReviewDecision? = null,
)

@Serializable
data class AudioAnnotationDraft(
  val id: String,
  val title: String,
  val audioPath: String,
  val sourceFingerprint: String,
  val durationMs: Long,
  val leadingSilenceMs: Long,
  @SerialName("bpm")
  val generatedSongBpm: Int,
  val length: ShakuhachiLength,
  val generatedEvents: List<AnnotationDraftEvent>,
  val reviewedEvents: List<AnnotationDraftEvent>,
  val pitchContour: List<PitchContourPoint>,
  val updatedAtEpochMs: Long,
  val sourceAudioPath: String = audioPath,
  val sourceAudioBpm: Int? = null,
  val sourceTempoConfidence: Float? = null,
  val preferredLength: ShakuhachiLength = length,
  val lengthSelectionMode: TranscriptionLengthMode = TranscriptionLengthMode.KNOWN_LENGTH,
  val resolvedLength: ShakuhachiLength? = null,
  val lengthCandidates: List<ShakuhachiLength> = emptyList(),
  val lengthIsAmbiguous: Boolean = false,
  val audioPreparationReport: AudioImportPreprocessingReport? = null,
  val audioChannelSelection: AudioChannelSelection = AudioChannelSelection.MIX,
)

data class AnnotationDraftSource(
  val id: String,
  val title: String,
  val audioPath: String,
  val sourceFingerprint: String,
  val sourceAudioPath: String = audioPath,
)

interface AnnotationDraftStorage {
  fun copyRecording(
    sourcePath: String,
    displayName: String,
  ): AnnotationDraftSource

  fun load(id: String): AudioAnnotationDraft?

  fun loadAll(): List<AudioAnnotationDraft>

  fun loadLatest(): AudioAnnotationDraft?

  fun save(draft: AudioAnnotationDraft)
}
