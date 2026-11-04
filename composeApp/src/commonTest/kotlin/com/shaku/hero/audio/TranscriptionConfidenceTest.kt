package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiLength
import kotlin.test.Test
import kotlin.test.assertEquals

class TranscriptionConfidenceTest {
  @Test
  fun averagesConfidenceOnlyAcrossFramesClassifiedAsNotes() {
    val detector = SequencePitchDetector(listOf(0.6f, 0.8f, 1.0f))
    val session =
      FluteTranscriptionEngine(pitchDetector = detector).createSession(
        FluteTranscriptionEngine.TranscriptionConfig(ShakuhachiLength.L_1_8, bpm = 80),
        sampleRate = 48_000,
      )

    session.addSamples(FloatArray(2048 + 512 * 2))
    session.finish()

    assertEquals(0.8f, session.meanDetectedPitchConfidence, 0.0001f)
  }

  @Test
  fun confidenceIsZeroWhenNoSupportedPitchFrameIsDetected() {
    val detector = SequencePitchDetector(listOf(0.34f))
    val session =
      FluteTranscriptionEngine(pitchDetector = detector).createSession(
        FluteTranscriptionEngine.TranscriptionConfig(ShakuhachiLength.L_1_8, bpm = 80),
        sampleRate = 48_000,
      )

    session.addSamples(FloatArray(2048))
    session.finish()

    assertEquals(0f, session.meanDetectedPitchConfidence)
  }

  private class SequencePitchDetector(
    private val confidences: List<Float>,
  ) : PitchDetector {
    private var index = 0

    override fun detectPitch(
      samples: FloatArray,
      sampleRate: Int,
    ): PitchDetector.PitchResult {
      val confidence = confidences[index++ % confidences.size]
      return PitchDetector.PitchResult(pitch = 277f, confidence = confidence, timestamp = 0L)
    }

    override fun reset() {
      index = 0
    }
  }
}
