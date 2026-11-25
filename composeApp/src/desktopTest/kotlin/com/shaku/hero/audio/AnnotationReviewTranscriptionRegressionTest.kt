package com.shaku.hero.audio

import com.shaku.hero.data.JvmAudioFileReader
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AnnotationReviewTranscriptionRegressionTest {
  @Test
  fun review01ChoshiRemainsOneSustainedChi() {
    assertMatchesReviewedEvents(
      recordingName = "annotation-review-01",
      durationMs = 14_000L,
      expectedEvents = listOf(event(0L, 13_992L, ShakuhachiNote.CHI)),
    )
  }

  @Test
  fun review01StableSuboctaveEvidenceRecoversTheKnownLengthPitch() {
    val audio = readAudio("annotation-review-01")
    val frameSize =
      (
        AudioTranscriptionAnalysisGeometry.FRAME_SIZE_SAMPLES.toDouble() * audio.sampleRate /
          AudioTranscriptionAnalysisGeometry.REFERENCE_SAMPLE_RATE
      ).roundToInt()
    val hopSize =
      (
        AudioTranscriptionAnalysisGeometry.HOP_SIZE_SAMPLES.toDouble() * audio.sampleRate /
          AudioTranscriptionAnalysisGeometry.REFERENCE_SAMPLE_RATE
      ).roundToInt()
    val frames = PyinPitchDetector(frameSizeSamples = frameSize).analyze(audio.samples, audio.sampleRate, hopSize)
    val supportedPitches = ShakuhachiPitchDatabase.getPitchesWithRegister(ShakuhachiLength.L_1_8)
    val minimumRecoveryRms = estimateRecoveryRmsThreshold(frames)
    TranscriptionHarmonicCorrection.correct(
      frames,
      audio.samples,
      audio.sampleRate,
      minimumRecoveryRms,
      supportedPitches,
    )
    val targetFrequency =
      supportedPitches
        .first { pitch -> pitch.note == ShakuhachiNote.CHI && pitch.register == ShakuhachiRegister.OTSU }
        .frequency
    val recoveredFrameCount =
      frames.count { frame ->
        frame.selected.pitchHz?.let { pitchHz -> abs(pitchHz - targetFrequency) <= 0.1f } == true
      }
    assertTrue(
      recoveredFrameCount >= frames.size * 0.8,
      "Expected sustained OTSU CHI recovery; got $recoveredFrameCount/${frames.size} frames.",
    )
  }

  @Test
  fun review02OumanoOyakoMatchesReviewedEvents() {
    assertMatchesReviewedEvents(
      recordingName = "annotation-review-02",
      durationMs = 14_000L,
      expectedEvents =
        listOf(
          event(0L, 311L, ShakuhachiNote.HI),
          event(311L, 1_047L, ShakuhachiNote.HI),
          event(1_047L, 2_156L, ShakuhachiNote.RI),
          event(2_156L, 2_922L, ShakuhachiNote.CHI),
          event(2_922L, 3_971L, ShakuhachiNote.REST),
          event(3_971L, 5_015L, ShakuhachiNote.RI),
          event(5_015L, 5_339L, ShakuhachiNote.CHI),
          event(5_339L, 5_781L, ShakuhachiNote.CHI),
          event(5_781L, 6_740L, ShakuhachiNote.RI),
          event(6_740L, 7_102L, ShakuhachiNote.CHI),
          event(7_102L, 7_465L, ShakuhachiNote.CHI),
          event(7_465L, 8_440L, ShakuhachiNote.RE),
          event(8_440L, 9_553L, ShakuhachiNote.RE),
          event(9_553L, 11_776L, ShakuhachiNote.TSU),
          event(11_776L, 14_000L, ShakuhachiNote.REST),
        ),
    )
  }

  @Test
  fun review03ZangemonMatchesReviewedEvents() {
    assertMatchesReviewedEvents(
      recordingName = "annotation-review-03",
      durationMs = 14_000L,
      expectedEvents =
        listOf(
          event(0L, 556L, ShakuhachiNote.TSU),
          event(556L, 2_949L, ShakuhachiNote.TSU),
          event(2_949L, 4_192L, ShakuhachiNote.RE),
          event(4_192L, 6_760L, ShakuhachiNote.RE),
          event(6_760L, 8_250L, ShakuhachiNote.REST),
          event(8_250L, 9_833L, ShakuhachiNote.RE),
          event(9_833L, 10_801L, ShakuhachiNote.RE),
          event(10_801L, 11_399L, ShakuhachiNote.RE),
          event(11_399L, 11_833L, ShakuhachiNote.RE),
          event(11_833L, 12_221L, ShakuhachiNote.RE),
          event(12_221L, 12_540L, ShakuhachiNote.RE),
          event(12_540L, 12_881L, ShakuhachiNote.RE),
          event(12_881L, 13_207L, ShakuhachiNote.RE),
          event(13_207L, 13_603L, ShakuhachiNote.RE),
          event(13_603L, 13_990L, ShakuhachiNote.RE),
        ),
    )
  }

  private fun assertMatchesReviewedEvents(
    recordingName: String,
    durationMs: Long,
    expectedEvents: List<ReviewedEvent>,
  ) {
    val transcription =
      AudioFileTranscriber(JvmAudioFileReader()).transcribe(
        filePath = "annotation-audio://$recordingName.wav",
        preferredLength = ShakuhachiLength.L_1_8,
        bpmOverride = GENERATED_BPM,
        lengthSelectionMode = TranscriptionLengthMode.KNOWN_LENGTH,
      )
    var cursorMs = transcription.leadingSilenceMs
    val actualEvents =
      transcription.notes.map { note ->
        val startMs = cursorMs
        val noteDurationMs = note.measuredDurationMs ?: note.noteDuration * 15_000L / GENERATED_BPM
        cursorMs += noteDurationMs
        DetectedEvent(startMs, cursorMs, note.note, note.register)
      }

    assertEquals(
      expectedEvents.map { expected -> expected.note },
      actualEvents.map { actual -> actual.note },
      "$recordingName note sequence; actual events: $actualEvents; " +
        "support=${transcription.supportedPitchFrameCoverage}, mean=${transcription.meanSupportedCandidateScore}, " +
        "pitch sample=${transcription.pitchContour.filterIndexed { index, _ -> index % 40 == 0 }.take(20)}",
    )
    assertEquals(expectedEvents.size, actualEvents.size, "$recordingName event count")
    assertEquals(
      expectedEvents.map { _ -> ShakuhachiRegister.OTSU },
      actualEvents.map { actual -> actual.register },
      "$recordingName register sequence",
    )

    expectedEvents.indices.forEach { index ->
      val expected = expectedEvents[index]
      val actual = actualEvents[index]
      assertTrue(
        abs(actual.startMs - expected.startMs) <= EVENT_BOUNDARY_TOLERANCE_MS,
        "$recordingName event ${index + 1} start: expected ${expected.startMs} ms, got ${actual.startMs} ms",
      )
      assertTrue(
        abs(actual.endMs - expected.endMs) <= EVENT_BOUNDARY_TOLERANCE_MS,
        "$recordingName event ${index + 1} end: expected ${expected.endMs} ms, got ${actual.endMs} ms",
      )
    }
    assertTrue(
      abs(cursorMs - durationMs) <= EVENT_BOUNDARY_TOLERANCE_MS,
      "$recordingName events cover $cursorMs ms, expected $durationMs ms",
    )
  }

  private fun readAudio(recordingName: String): DecodedAudio {
    var sampleRate = 0
    var sampleCount = 0
    val chunks = ArrayList<FloatArray>()
    JvmAudioFileReader().streamAudioFile(
      path = "annotation-audio://$recordingName.wav",
      onInfo = { info -> sampleRate = info.sampleRate },
      onSamples = { samples ->
        chunks.add(samples.copyOf())
        sampleCount += samples.size
      },
    )
    val samples = FloatArray(sampleCount)
    var sampleOffset = 0
    chunks.forEach { chunk ->
      chunk.copyInto(samples, sampleOffset)
      sampleOffset += chunk.size
    }
    return DecodedAudio(sampleRate, samples)
  }

  private fun event(
    startMs: Long,
    endMs: Long,
    note: ShakuhachiNote,
  ) = ReviewedEvent(startMs, endMs, note)

  private data class ReviewedEvent(
    val startMs: Long,
    val endMs: Long,
    val note: ShakuhachiNote,
  )

  private data class DetectedEvent(
    val startMs: Long,
    val endMs: Long,
    val note: ShakuhachiNote,
    val register: ShakuhachiRegister,
  )

  private data class DecodedAudio(
    val sampleRate: Int,
    val samples: FloatArray,
  )

  private companion object {
    const val GENERATED_BPM = 80
    const val EVENT_BOUNDARY_TOLERANCE_MS = 150L
  }
}
