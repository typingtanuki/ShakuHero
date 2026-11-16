package com.shaku.hero.audio

import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PyinPitchDetectorTest {
  @Test
  fun wholeSignalAnalysisKeepsPitchCandidatesAndDecodesStableTone() {
    val sampleRate = 8_000
    val pitchHz = 440.0
    val samples =
      FloatArray(sampleRate) { index ->
        sin(2.0 * PI * pitchHz * index / sampleRate).toFloat()
      }

    val frames =
      PyinPitchDetector(frameSizeSamples = 2_048).analyze(
        samples = samples,
        sampleRate = sampleRate,
        hopSizeSamples = 512,
        minFrequencyHz = 150f,
        maxFrequencyHz = 900f,
      )
    assertEquals(16, frames.size)
    for (frame in frames) {
      val matchingCandidate =
        frame.candidates.firstOrNull { candidate ->
          val pitch = candidate.pitchHz
          pitch != null && kotlin.math.abs(pitch - pitchHz) < 5f
        }
      assertNotNull(matchingCandidate, "Expected a 440 Hz candidate at ${frame.startSample}")
      assertTrue(matchingCandidate.periodicityEvidence > 0.5f, "Expected strong periodicity support for a clean tone")
      assertTrue(matchingCandidate.probability > 0.95f, "Expected threshold mass on the first qualifying pitch")
      val totalProbability = frame.candidates.sumOf { candidate -> candidate.probability.toDouble() }
      assertTrue(kotlin.math.abs(totalProbability - 1.0) < 0.0001, "Candidate probabilities sum to $totalProbability")
      val selectedPitch = frame.selected.pitchHz
      assertNotNull(selectedPitch, "Expected a decoded pitch at ${frame.startSample}")
      assertTrue(kotlin.math.abs(selectedPitch - pitchHz) < 5f, "Decoded $selectedPitch Hz")
    }
  }

  @Test
  fun candidateLimitMovesDiscardedPitchMassToUnvoiced() {
    val sampleRate = 8_000
    val samples =
      FloatArray(sampleRate) { index ->
        (
          0.4 * sin(2.0 * PI * 660.0 * index / sampleRate) +
            0.2 * sin(2.0 * PI * 880.0 * index / sampleRate)
        ).toFloat()
      }
    val allCandidates =
      PyinPitchDetector(frameSizeSamples = 2_048, maxCandidatesPerFrame = 3)
        .analyze(samples, sampleRate, 512, minFrequencyHz = 300f, maxFrequencyHz = 900f)
        .first()
    val limitedCandidates =
      PyinPitchDetector(frameSizeSamples = 2_048, maxCandidatesPerFrame = 1)
        .analyze(samples, sampleRate, 512, minFrequencyHz = 300f, maxFrequencyHz = 900f)
        .first()
    val allVoiced = allCandidates.candidates.filter { candidate -> candidate.pitchHz != null }
    val limitedVoiced = limitedCandidates.candidates.first { candidate -> candidate.pitchHz != null }

    assertTrue(allVoiced.size >= 2, "Expected multiple pitch minima in the mixed tone")
    assertEquals(allVoiced.first().pitchHz, limitedVoiced.pitchHz)
    assertTrue(
      kotlin.math.abs(allVoiced.first().probability - limitedVoiced.probability) < 0.0001f,
      "Candidate cap inflated retained pitch probability: ${allVoiced.first()} vs $limitedVoiced",
    )
    assertTrue(
      limitedCandidates.candidates.last().probability > allCandidates.candidates.last().probability,
      "Discarded pitch mass was not assigned to the unvoiced hypothesis",
    )
  }

  @Test
  fun broadbandNoiseHasInsufficientPeriodicityEvidenceForPitchRecovery() {
    val sampleRate = 8_000
    val random = kotlin.random.Random(41)
    val noise = FloatArray(2_048) { random.nextFloat() * 0.2f - 0.1f }
    val frame =
      PyinPitchDetector(frameSizeSamples = 2_048)
        .analyze(noise, sampleRate, 512, minFrequencyHz = 150f, maxFrequencyHz = 900f)
        .first()

    assertTrue(frame.candidates.filter { candidate -> candidate.pitchHz != null }.all { candidate -> candidate.periodicityEvidence < 0.5f })
  }

  @Test
  fun decodesQuietButAudibleContinuousTone() {
    val sampleRate = 8_000
    val pitchHz = 440.0
    val samples =
      FloatArray(sampleRate) { index ->
        (sin(2.0 * PI * pitchHz * index / sampleRate) * 0.0005).toFloat()
      }

    val frames =
      PyinPitchDetector(frameSizeSamples = 2_048).analyze(
        samples = samples,
        sampleRate = sampleRate,
        hopSizeSamples = 512,
        minFrequencyHz = 150f,
        maxFrequencyHz = 900f,
      )

    for (frame in frames) {
      val selectedPitch = frame.selected.pitchHz
      assertNotNull(selectedPitch, "Expected a pitch from an audible quiet frame at ${frame.startSample}")
      assertTrue(kotlin.math.abs(selectedPitch - pitchHz) < 5f, "Decoded $selectedPitch Hz")
    }
  }
}
