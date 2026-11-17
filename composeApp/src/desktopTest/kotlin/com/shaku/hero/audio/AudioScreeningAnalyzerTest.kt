package com.shaku.hero.audio

import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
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
