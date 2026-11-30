package com.shaku.hero.data

import com.shaku.hero.audio.AudioImportPreprocessingReport
import kotlinx.serialization.Serializable

@Serializable
data class TranscriptionDiagnostics(
  val sourceFileName: String,
  val sourceSha256: String,
  val generatorSha256: String?,
  val preferredLength: ShakuhachiLength,
  val lengthSelectionMode: String,
  val bpmOverride: Int?,
  val cleanupMode: String,
  val multiPass: Boolean,
  val continuousMelody: Boolean,
  val volumeDynamics: Boolean,
  val detectedSourceBpm: Int?,
  val sourceTempoConfidence: Float?,
  val leadingSilenceMs: Long,
  val notationTranspositionSemitones: Int,
  val lengthIsAmbiguous: Boolean,
  val plausibleLengths: List<ShakuhachiLength>,
  val recordingTuningCents: Float?,
  val meanSupportedCandidateScore: Float,
  val supportedPitchFrameCoverage: Float,
  val untransposedIntervalsFromRo: List<Int?>,
  val pitchedEventCount: Int,
  val restEventCount: Int,
  val meriEventCount: Int,
  val daiMeriEventCount: Int,
  val octaveTransitionCount: Int,
  val repeatedPitchEdgeCount: Int,
  val uncertainEventNumbers: List<Int>,
  val audioPreparationReport: AudioImportPreprocessingReport? = null,
  val audioChannelSelection: AudioChannelSelection = AudioChannelSelection.MIX,
  val formatVersion: Int = 1,
  val metricSemantics: String = "detector-support-and-structural-flags-not-calibrated-note-accuracy",
)
