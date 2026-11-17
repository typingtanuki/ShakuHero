package com.shaku.hero.audio

import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AudioScreeningAnalyzerTest {
  @Test
  fun singleWindLikeToneProducesReviewableCandidate() {
    val report =
      analyze(
        samples = tone(440.0),
        evidence = AudioEventEvidence(0.7f, 0.8f, 0f, 0f, 0f, 0f, emptyList()),
      )

    assertEquals(ScreeningOutcome.SOLO_LIKELY, report.outcome)
    assertTrue("prototype_requires_review" in report.reasonCodes)
    assertEquals(1, report.windows.size)
    assertTrue(report.windows.all { it.active })
  }

  @Test
  fun voiceEvidenceClassifiesWindowAsMixed() {
    val report =
      analyze(
        samples = tone(440.0),
        evidence = AudioEventEvidence(0.7f, 0.8f, 0.25f, 0f, 0f, 0f, emptyList()),
      )

    assertEquals(ScreeningOutcome.MIXED, report.outcome)
    assertEquals(listOf("competing_audio_evidence"), report.reasonCodes)
  }

  @Test
  fun independentSimultaneousTonesAreNotMarkedSoloCandidate() {
    val samples =
      FloatArray(16_000 * 5) { index ->
        val time = index.toDouble() / 16_000
        (0.35 * sin(2.0 * PI * 440.0 * time) + 0.35 * sin(2.0 * PI * 660.0 * time)).toFloat()
      }
    val report =
      analyze(
        samples = samples,
        evidence = AudioEventEvidence(0.7f, 0.8f, 0f, 0f, 0f, 0f, emptyList()),
      )

    assertEquals(ScreeningOutcome.MIXED, report.outcome)
    assertTrue(report.windows.first().multiplePitchRatio!! >= 0.25f)
  }

  @Test
  fun silenceAbstainsWithoutCallingModel() {
    val classifier = FakeClassifier(AudioEventEvidence(1f, 1f, 0f, 0f, 0f, 0f, emptyList()))
    val report = AudioScreeningAnalyzer.analyze("silence.wav", FloatArray(80_000), 16_000, "hash", classifier, 0.05f)

    assertEquals(ScreeningOutcome.UNCERTAIN, report.outcome)
    assertEquals(listOf("no_active_audio"), report.reasonCodes)
    assertEquals(0, classifier.calls)
  }

  @Test
  fun trainedClassifierUsesRecordingFeaturesAndEmitsThresholdedDecision() {
    val report = reportWithWindows(listOf(activeWindow(0.2f, 0.4f)))
    val model =
      SoloMixedScreeningModel(
        version = "test-recording-model",
        featureNames = ScreeningClassifierFeatures.names,
        means = List(ScreeningClassifierFeatures.names.size) { 0.0 },
        scales = List(ScreeningClassifierFeatures.names.size) { 1.0 },
        weights = List(ScreeningClassifierFeatures.names.size) { 0.0 },
        bias = 2.0,
        soloThreshold = 0.8,
        mixedThreshold = 0.3,
      )

    val features = ScreeningClassifierFeatures.from(report)
    val classified = model.applyTo(report)

    assertEquals(28, features.size)
    assertEquals(0.2, features[0], 0.0001)
    assertEquals(0.2, features[1], 0.0001)
    assertEquals(1.0, features[2], 0.0001)
    assertEquals(0.2, features[3], 0.0001)
    assertEquals(0.4, features[24], 0.0001)
    assertEquals(0.4, features[25], 0.0001)
    assertEquals(1.0, features[26], 0.0001)
    assertEquals(0.4, features[27], 0.0001)
    assertTrue(classified.classifierScore!! in 0.88f..0.89f)
    assertEquals("test-recording-model", classified.classifierModelVersion)
    assertEquals(ScreeningOutcome.SOLO_LIKELY, classified.outcome)
    assertTrue("assumes_shakuhachi_present" in classified.reasonCodes)
    assertEquals(ScreeningOutcome.MIXED, model.copy(bias = -2.0).applyTo(report).outcome)
    assertEquals(ScreeningOutcome.UNCERTAIN, model.copy(bias = 0.0).applyTo(report).outcome)
  }

  @Test
  fun trainedClassifierAbstainsForSilence() {
    val report = reportWithWindows(emptyList())
    val model =
      SoloMixedScreeningModel(
        version = "test-recording-model",
        featureNames = ScreeningClassifierFeatures.names,
        means = List(ScreeningClassifierFeatures.names.size) { 0.0 },
        scales = List(ScreeningClassifierFeatures.names.size) { 1.0 },
        weights = List(ScreeningClassifierFeatures.names.size) { 0.0 },
        bias = 2.0,
        soloThreshold = 0.8,
        mixedThreshold = 0.3,
      )

    val classified = model.applyTo(report)

    assertEquals(ScreeningOutcome.UNCERTAIN, classified.outcome)
    assertNull(classified.classifierScore)
    assertEquals(listOf("no_active_audio"), classified.reasonCodes)
  }

  private fun reportWithWindows(windows: List<ScreeningWindow>): AudioScreeningReport =
    AudioScreeningReport(
      path = "sample.wav",
      durationMs = 5_000,
      contentSha256 = "test-hash",
      modelVersion = "test-model",
      policyVersion = "test-policy",
      outcome = ScreeningOutcome.UNCERTAIN,
      reasonCodes = emptyList(),
      aggregateScores = emptyMap(),
      activeWindowCount = windows.size,
      windows = windows,
    )

  private fun activeWindow(
    wind: Float,
    multiplePitchRatio: Float,
  ): ScreeningWindow =
    ScreeningWindow(
      startMs = 0,
      durationMs = 5_000,
      active = true,
      eventScores = mapOf("wind" to wind),
      multiplePitchRatio = multiplePitchRatio,
      topEvents = emptyList(),
    )

  private fun analyze(
    samples: FloatArray,
    evidence: AudioEventEvidence,
  ): AudioScreeningReport =
    AudioScreeningAnalyzer.analyze(
      path = "sample.wav",
      samples = samples,
      sampleRate = 16_000,
      contentSha256 = "test-hash",
      classifier = FakeClassifier(evidence),
      candidateThreshold = 0.05f,
    )

  private fun tone(frequencyHz: Double): FloatArray =
    FloatArray(16_000 * 5) { index -> (0.5 * sin(2.0 * PI * frequencyHz * index / 16_000)).toFloat() }

  private class FakeClassifier(
    private val evidence: AudioEventEvidence,
  ) : AudioWindowClassifier {
    override val modelVersion: String = "test-model"
    var calls: Int = 0

    override fun classify(
      samples: FloatArray,
      offset: Int,
      length: Int,
    ): AudioEventEvidence {
      calls++
      return evidence
    }

    override fun close() = Unit
  }
}
