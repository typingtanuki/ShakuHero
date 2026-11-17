package com.shaku.hero.screening

import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AudioScreeningAnalyzerTest {
  @Test
  fun soloDecisionRequiresWindAndStableMonophonicEvidenceAcrossActiveWindows() {
    val analyzer = AudioScreeningAnalyzer(FixedEventClassifier(windScores))
    val result = analyzer.analyze(tone(440.0), validHash)

    assertEquals(ScreeningDecision.SOLO_LIKELY, result.decision)
    assertEquals(1, result.activeWindowCount)
    assertEquals("MONOPHONIC_WIND_EVIDENCE", result.reasonCodes.single())
    assertEquals(listOf(AudioActiveSpan(0L, 960L)), result.activeSpans)
    assertTrue(result.windows.single().voicedFrameFraction >= 0.75f)
    assertTrue(result.windows.single().multiPitchFrameFraction <= 0.10f)
  }

  @Test
  fun accompanimentEventEvidencePreventsSoloClassification() {
    val analyzer = AudioScreeningAnalyzer(FixedEventClassifier(windScores.copy(pluckedStringInstrument = 0.8f)))
    val result = analyzer.analyze(tone(440.0), validHash)

    assertEquals(ScreeningDecision.MIXED, result.decision)
    assertEquals("MIXED_EVENT_OR_MULTI_PITCH_EVIDENCE", result.reasonCodes.single())
  }

  @Test
  fun aggregatesOverlappingWindowsAndRetainsInputAndModelVersions() {
    val analyzer = AudioScreeningAnalyzer(FixedEventClassifier(windScores))
    val result = analyzer.analyze(tone(440.0, 23_040), validHash)

    assertEquals(validHash, result.contentHash)
    assertEquals("test-model", result.modelVersion)
    assertEquals(1_440L, result.durationMs)
    assertEquals(2, result.windows.size)
    assertEquals(2, result.activeWindowCount)
    assertEquals(listOf(AudioActiveSpan(0L, 1_440L)), result.activeSpans)
  }

  @Test
  fun nonPeriodicAndSilentInputsRemainUncertain() {
    val analyzer = AudioScreeningAnalyzer(FixedEventClassifier(silentScores))
    val silence = analyzer.analyze(FloatArray(15_360), validHash)
    val noise = analyzer.analyze(FloatArray(15_360) { index -> if (index % 2 == 0) 0.08f else -0.08f }, validHash)

    assertEquals(ScreeningDecision.UNCERTAIN, silence.decision)
    assertEquals(listOf("NO_ACTIVE_AUDIO"), silence.reasonCodes)
    assertEquals(
      ScreeningDecision.UNCERTAIN,
      noise.decision,
      "voiced=${noise.windows.single().voicedFrameFraction}, multiPitch=${noise.windows.single().multiPitchFrameFraction}",
    )
    assertEquals(1, noise.activeWindowCount)
  }

  @Test
  fun nonHarmonicConcurrentPitchesAreReportedAsMixedEvidence() {
    val analyzer = AudioScreeningAnalyzer(FixedEventClassifier(windScores))
    val samples =
      FloatArray(15_360) { index ->
        val time = index.toDouble() / 16_000.0
        (0.18 * sin(2.0 * PI * 220.0 * time) + 0.18 * sin(2.0 * PI * 330.0 * time)).toFloat()
      }
    val result = analyzer.analyze(samples, validHash)

    assertTrue(
      result.windows.single().multiPitchFrameFraction >= 0.30f,
      "multiPitch=${result.windows.single().multiPitchFrameFraction}, voiced=${result.windows.single().voicedFrameFraction}",
    )
    assertEquals(ScreeningDecision.MIXED, result.decision)
  }

  private fun tone(
    frequencyHz: Double,
    sampleCount: Int = 15_360,
  ): FloatArray =
    FloatArray(sampleCount) { index ->
      (0.3 * sin(2.0 * PI * frequencyHz * index / 16_000.0)).toFloat()
    }

  private data class FixedEventClassifier(
    private val scores: AudioEventScores,
  ) : AudioEventClassifier {
    override val modelVersion = "test-model"

    override fun classifyWindow(samples: FloatArray): AudioEventScores = scores
  }

  private companion object {
    val validHash = "a".repeat(64)
    val windScores = AudioEventScores(0.8f, 0.7f, 0.0f, 0.0f, 0.0f, 0.0f, 0.8f)
    val silentScores = AudioEventScores(0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f)
  }
}
