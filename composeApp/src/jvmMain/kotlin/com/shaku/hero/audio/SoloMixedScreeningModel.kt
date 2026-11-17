package com.shaku.hero.audio

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.math.ceil
import kotlin.math.exp

@Serializable
internal data class SoloMixedScreeningModel(
  val version: String,
  val featureNames: List<String>,
  val means: List<Double>,
  val scales: List<Double>,
  val weights: List<Double>,
  val bias: Double,
  val soloThreshold: Double,
  val mixedThreshold: Double,
) {
  init {
    val featureCount = ScreeningClassifierFeatures.names.size
    require(version.isNotBlank()) { "Classifier model version must not be blank." }
    require(featureNames == ScreeningClassifierFeatures.names) { "Classifier feature schema does not match this application." }
    require(means.size == featureCount && scales.size == featureCount && weights.size == featureCount) {
      "Classifier normalization and weight arrays must match the feature schema."
    }
    require(means.all { it.isFinite() } && scales.all { it.isFinite() } && weights.all { it.isFinite() } && bias.isFinite()) {
      "Classifier model values must be finite."
    }
    require(scales.all { it > 0.0 }) { "Classifier normalization scales must be positive." }
    require(mixedThreshold in 0.0..1.0 && soloThreshold in 0.0..1.0 && mixedThreshold < soloThreshold) {
      "Classifier thresholds must be ordered values between 0 and 1."
    }
  }

  fun applyTo(report: AudioScreeningReport): AudioScreeningReport {
    if (report.error != null || report.activeWindowCount == 0) {
      return report.copy(
        classifierModelVersion = version,
        policyVersion = POLICY_VERSION,
        outcome = ScreeningOutcome.UNCERTAIN,
        reasonCodes = if (report.error != null) report.reasonCodes else listOf("no_active_audio"),
      )
    }

    val features = ScreeningClassifierFeatures.from(report)
    var logit = bias
    for (index in weights.indices) {
      logit += weights[index] * ((features[index] - means[index]) / scales[index])
    }
    val score =
      when {
        logit >= 0.0 -> 1.0 / (1.0 + exp(-logit))
        else -> exp(logit) / (1.0 + exp(logit))
      }
    val outcome =
      when {
        score >= soloThreshold -> ScreeningOutcome.SOLO_LIKELY
        score <= mixedThreshold -> ScreeningOutcome.MIXED
        else -> ScreeningOutcome.UNCERTAIN
      }
    val reason =
      when (outcome) {
        ScreeningOutcome.SOLO_LIKELY -> "trained_solo_candidate"
        ScreeningOutcome.MIXED -> "trained_mixed_recording"
        ScreeningOutcome.UNCERTAIN -> "trained_classifier_uncertain"
      }
    return report.copy(
      classifierScore = score.toFloat(),
      classifierModelVersion = version,
      policyVersion = POLICY_VERSION,
      outcome = outcome,
      reasonCodes =
        listOf(
          reason,
          "assumes_shakuhachi_present",
          "experimental_recording_level_classifier_requires_review",
        ),
    )
  }

  companion object {
    private const val POLICY_VERSION = "shakuhachi-solo-mixed-recording-v1"

    fun load(path: String): SoloMixedScreeningModel = Json.decodeFromString(File(path).readText())
  }
}

internal object ScreeningClassifierFeatures {
  private val scoreKeys =
    listOf("wind", "flute", "voice", "plucked_strings", "percussion", "ensemble", "multiple_pitch_ratio")
  private val thresholds = listOf(0.05f, 0.05f, 0.05f, 0.05f, 0.05f, 0.05f, 0.25f)
  val names: List<String> = scoreKeys.flatMap { key -> listOf("$key.mean", "$key.p90", "$key.above_threshold", "$key.max") }

  fun from(report: AudioScreeningReport): DoubleArray {
    val activeWindows = report.windows.filter(ScreeningWindow::active)
    require(activeWindows.isNotEmpty()) { "Cannot extract classifier features from a recording with no active windows." }
    val features = DoubleArray(names.size)
    for (keyIndex in scoreKeys.indices) {
      val key = scoreKeys[keyIndex]
      val values =
        activeWindows
          .map { window ->
            if (key == "multiple_pitch_ratio") window.multiplePitchRatio ?: 0f else window.eventScores[key] ?: 0f
          }.sorted()
      val base = keyIndex * 4
      features[base] = values.average()
      features[base + 1] = values[(ceil(values.size * 0.9).toInt() - 1).coerceAtLeast(0)].toDouble()
      features[base + 2] = values.count { it >= thresholds[keyIndex] }.toDouble() / values.size
      features[base + 3] = values.last().toDouble()
    }
    return features
  }
}
