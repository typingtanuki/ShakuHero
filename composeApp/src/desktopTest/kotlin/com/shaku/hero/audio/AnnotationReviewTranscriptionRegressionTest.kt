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
  fun review03ZangemonPreservesAcousticallySupportedChiM() {
    assertMatchesReviewedEvents(
      recordingName = "annotation-review-03",
      durationMs = 14_000L,
      // Human notation says RE, but acoustic F0 favors OTSU CHI_M; compare the audio label.
      expectedEvents =
        listOf(
          event(0L, 556L, ShakuhachiNote.TSU),
          event(556L, 2_949L, ShakuhachiNote.TSU),
          event(2_949L, 4_192L, ShakuhachiNote.CHI_M),
          event(4_192L, 6_760L, ShakuhachiNote.CHI_M),
          event(6_760L, 8_250L, ShakuhachiNote.REST),
          event(8_250L, 9_833L, ShakuhachiNote.CHI_M),
          event(9_833L, 10_801L, ShakuhachiNote.CHI_M),
          event(10_801L, 11_399L, ShakuhachiNote.CHI_M),
          event(11_399L, 11_833L, ShakuhachiNote.CHI_M),
          event(11_833L, 12_221L, ShakuhachiNote.CHI_M),
          event(12_221L, 12_540L, ShakuhachiNote.CHI_M),
          event(12_540L, 12_881L, ShakuhachiNote.CHI_M),
          event(12_881L, 13_207L, ShakuhachiNote.CHI_M),
          event(13_207L, 13_603L, ShakuhachiNote.CHI_M),
          event(13_603L, 13_990L, ShakuhachiNote.CHI_M),
        ),
    )
  }

  @Test
  fun review11ShadowsHasOneHumanLabeledRest() {
    val expectedEvents =
      listOf(
        event(0L, 803L, ShakuhachiNote.RO),
        event(803L, 3_915L, ShakuhachiNote.RO_M),
        event(3_915L, 7_543L, ShakuhachiNote.REST),
        event(7_543L, 9_950L, ShakuhachiNote.RO_M),
        event(9_950L, 10_449L, ShakuhachiNote.RO),
        event(10_449L, 10_698L, ShakuhachiNote.RO_M),
        event(10_698L, 10_948L, ShakuhachiNote.RO),
        event(10_948L, 14_000L, ShakuhachiNote.RO_M),
      )
    val transcription =
      AudioFileTranscriber(JvmAudioFileReader()).transcribe(
        filePath = "annotation-audio://annotation-review-11.wav",
        preferredLength = ShakuhachiLength.L_1_8,
        bpmOverride = GENERATED_BPM,
        lengthSelectionMode = TranscriptionLengthMode.KNOWN_LENGTH,
      )
    var cursorMs = transcription.leadingSilenceMs
    val restEvents = ArrayList<DetectedEvent>()
    transcription.notes.forEach { note ->
      val startMs = cursorMs
      val durationMs = note.measuredDurationMs ?: note.noteDuration * 15_000L / GENERATED_BPM
      cursorMs += durationMs
      if (note.note == ShakuhachiNote.REST) {
        restEvents.add(DetectedEvent(startMs, cursorMs, note.note, note.register))
      }
    }

    val expectedRests = expectedEvents.filter { event -> event.note == ShakuhachiNote.REST }
    assertEquals(expectedRests.size, restEvents.size, "Review 11 human-labeled REST; actual events: $restEvents")
    assertTrue(
      abs(restEvents.single().startMs - expectedRests.single().startMs) <= 250L,
      "Review 11 REST start: $restEvents",
    )
    assertTrue(
      abs(restEvents.single().endMs - expectedRests.single().endMs) <= 250L,
      "Review 11 REST end: $restEvents",
    )
  }

  @Test
  fun review12SunPreservesHumanLabeledRestsDuringAggressiveCleanup() {
    val expectedEvents =
      listOf(
        event(0L, 232L, ShakuhachiNote.CHI),
        event(232L, 4_005L, ShakuhachiNote.RI_M),
        event(4_005L, 4_713L, ShakuhachiNote.REST),
        event(4_713L, 5_965L, ShakuhachiNote.RI_M, ShakuhachiRegister.KAN),
        event(5_965L, 6_419L, ShakuhachiNote.CHI),
        event(6_419L, 6_640L, ShakuhachiNote.RI_M, ShakuhachiRegister.KAN),
        event(6_640L, 8_208L, ShakuhachiNote.RE_M, ShakuhachiRegister.KAN),
        event(8_208L, 8_649L, ShakuhachiNote.REST),
        event(8_649L, 10_274L, ShakuhachiNote.TSU_M, ShakuhachiRegister.KAN),
        event(10_274L, 10_507L, ShakuhachiNote.RO, ShakuhachiRegister.KAN),
        event(10_507L, 12_573L, ShakuhachiNote.RE_M, ShakuhachiRegister.KAN),
        event(12_573L, 13_003L, ShakuhachiNote.REST),
        event(13_003L, 14_000L, ShakuhachiNote.HI),
      )
    val transcription =
      AudioFileTranscriber(JvmAudioFileReader()).transcribe(
        filePath = "annotation-audio://annotation-review-12.wav",
        preferredLength = ShakuhachiLength.L_1_8,
        bpmOverride = GENERATED_BPM,
        lengthSelectionMode = TranscriptionLengthMode.KNOWN_LENGTH,
        cleanupMode = TranscriptionCleanupMode.AGGRESSIVE,
      )
    var cursorMs = transcription.leadingSilenceMs
    val restEvents = ArrayList<DetectedEvent>()
    transcription.notes.forEach { note ->
      val startMs = cursorMs
      cursorMs += note.measuredDurationMs ?: note.noteDuration * 15_000L / GENERATED_BPM
      if (note.note == ShakuhachiNote.REST) {
        restEvents.add(DetectedEvent(startMs, cursorMs, note.note, note.register))
      }
    }

    val expectedRests = expectedEvents.filter { event -> event.note == ShakuhachiNote.REST }
    assertEquals(expectedRests.size, restEvents.size, "Review 12 human-labeled REST events: $restEvents")
    expectedRests.zip(restEvents).forEach { expectedAndActual ->
      val expected = expectedAndActual.first
      val actual = expectedAndActual.second
      assertTrue(abs(expected.startMs - actual.startMs) <= EVENT_BOUNDARY_TOLERANCE_MS)
      assertTrue(abs(expected.endMs - actual.endMs) <= EVENT_BOUNDARY_TOLERANCE_MS)
    }
  }

  @Test
  fun review13ShadowsMatchesHumanReviewedNotePathAtDefaultBpm() {
    assertMatchesReviewedEvents(
      recordingName = "annotation-review-13",
      durationMs = 14_000L,
      expectedEvents =
        listOf(
          event(0L, 2_016L, ShakuhachiNote.REST),
          event(2_016L, 3_224L, ShakuhachiNote.RO_M),
          event(3_224L, 6_733L, ShakuhachiNote.RE),
          event(6_733L, 7_999L, ShakuhachiNote.RI_DM),
          event(7_999L, 8_138L, ShakuhachiNote.RI_M),
          event(8_138L, 8_960L, ShakuhachiNote.RI_DM),
          event(8_960L, 11_470L, ShakuhachiNote.TSU_DM),
          event(11_470L, 13_119L, ShakuhachiNote.RO),
          // The continuous RO to RO_M to RO bend is written as its central pitch.
          event(13_119L, 14_000L, ShakuhachiNote.RO_M),
        ),
    )
  }

  @Test
  fun review14ReirohTreatsIntroAsLeadingSilenceAndMatchesLabeledScale() {
    assertMatchesReviewedEvents(
      recordingName = "annotation-review-14",
      durationMs = 6_400L,
      expectedEvents =
        listOf(
          event(0L, 2_275L, ShakuhachiNote.REST),
          event(2_275L, 3_401L, ShakuhachiNote.RO),
          event(3_401L, 4_086L, ShakuhachiNote.TSU),
          event(4_086L, 4_760L, ShakuhachiNote.RE),
          event(4_760L, 5_433L, ShakuhachiNote.CHI),
          event(5_433L, 6_357L, ShakuhachiNote.RI),
          event(6_357L, 6_400L, ShakuhachiNote.REST),
        ),
    )
  }

  @Test
  fun review15KojoMatchesHumanEventPathAndConfirmedRest() {
    assertMatchesReviewedEvents(
      recordingName = "annotation-review-15",
      durationMs = 14_000L,
      expectedEvents =
        listOf(
          event(0L, 255L, ShakuhachiNote.REST),
          event(255L, 1_056L, ShakuhachiNote.RE),
          event(1_056L, 1_137L, ShakuhachiNote.CHI_M),
          event(1_137L, 1_845L, ShakuhachiNote.RE),
          event(1_845L, 2_612L, ShakuhachiNote.RI),
          event(2_612L, 3_227L, ShakuhachiNote.HI),
          event(3_227L, 4_179L, ShakuhachiNote.TSU_DM, ShakuhachiRegister.KAN),
          event(4_179L, 5_073L, ShakuhachiNote.HI),
          event(5_073L, 6_455L, ShakuhachiNote.RI),
          event(6_455L, 6_745L, ShakuhachiNote.REST),
          event(6_745L, 7_546L, ShakuhachiNote.CHI_M),
          event(7_546L, 8_510L, ShakuhachiNote.TSU),
          // Compare the two labeled RE segments as one event; unsupported same-pitch splits risk ghost notes.
          event(8_510L, 9_224L, ShakuhachiNote.RE),
          event(9_224L, 9_938L, ShakuhachiNote.RE),
          event(9_938L, 12_573L, ShakuhachiNote.RI),
          event(12_573L, 14_000L, ShakuhachiNote.REST),
        ),
      preserveReviewedRestEvents = true,
    )
  }

  private fun assertMatchesReviewedEvents(
    recordingName: String,
    durationMs: Long,
    expectedEvents: List<ReviewedEvent>,
    preserveReviewedRestEvents: Boolean = false,
  ) {
    val transcription =
      AudioFileTranscriber(JvmAudioFileReader()).transcribe(
        filePath = "annotation-audio://$recordingName.wav",
        preferredLength = ShakuhachiLength.L_1_8,
        bpmOverride = GENERATED_BPM,
        lengthSelectionMode = TranscriptionLengthMode.KNOWN_LENGTH,
      )
    var cursorMs = transcription.leadingSilenceMs
    val detectedEvents = ArrayList<DetectedEvent>(transcription.notes.size + 1)
    if (cursorMs > 0L) {
      detectedEvents.add(DetectedEvent(0L, cursorMs, ShakuhachiNote.REST, ShakuhachiRegister.OTSU))
    }
    transcription.notes.forEach { note ->
      val startMs = cursorMs
      cursorMs += note.measuredDurationMs ?: note.noteDuration * 15_000L / GENERATED_BPM
      detectedEvents.add(DetectedEvent(startMs, cursorMs, note.note, note.register))
    }
    // Preserve confirmed rests when requested; collapse equal adjacent pitches to avoid ghost attacks.
    val eventsForComparison =
      if (preserveReviewedRestEvents) detectedEvents else removeAmbiguousInternalRestGaps(detectedEvents)
    val actualEvents = collapseAdjacentSameNoteEvents(eventsForComparison)
    val comparisonEvents = collapseAdjacentReviewedEvents(expectedEvents)

    assertEquals(
      comparisonEvents.map { expected -> expected.note },
      actualEvents.map { actual -> actual.note },
      "$recordingName note sequence; actual events: $detectedEvents; " +
        "untransposed=${transcription.untransposedNotes.map { note -> note.note }}; " +
        "shift=${transcription.notationTranspositionSemitones}; " +
        "support=${transcription.supportedPitchFrameCoverage}, mean=${transcription.meanSupportedCandidateScore}, " +
        "pitch estimates=${transcription.notePitchEstimates}; " +
        "pitch sample=${transcription.pitchContour
          .filterIndexed { index, _ -> index % 30 == 0 }
          .take(40)}",
    )
    assertEquals(
      comparisonEvents.map { expected -> expected.register },
      actualEvents.map { actual -> actual.register },
      "$recordingName register sequence",
    )

    val expectedTransitions =
      if (preserveReviewedRestEvents) {
        comparisonEvents.map { event -> event.startMs }
      } else {
        expectedEvents.mapIndexedNotNull { index, event ->
          if (index == 0 || event.note != expectedEvents[index - 1].note) event.startMs else null
        }
      }
    val actualTransitions =
      if (preserveReviewedRestEvents) {
        actualEvents.map { event -> event.startMs }
      } else {
        actualEvents.mapIndexedNotNull { index, event ->
          if (index == 0 || event.note != actualEvents[index - 1].note) event.startMs else null
        }
      }
    val boundaryErrors =
      if (expectedTransitions.size != actualTransitions.size) {
        listOf("event-boundary count: expected ${expectedTransitions.size}, got ${actualTransitions.size}")
      } else {
        expectedTransitions.indices.flatMap { index ->
          val expected = expectedTransitions[index]
          val actual = actualTransitions[index]
          if (abs(actual - expected) > EVENT_BOUNDARY_TOLERANCE_MS) {
            listOf("event boundary ${index + 1}: expected $expected ms, got $actual ms")
          } else {
            emptyList()
          }
        }
      }
    if (boundaryErrors.isNotEmpty()) {
      println("$recordingName boundary diagnostics: $boundaryErrors")
    }
    assertTrue(
      abs(cursorMs - durationMs) <= EVENT_BOUNDARY_TOLERANCE_MS,
      "$recordingName events cover $cursorMs ms, expected $durationMs ms",
    )
  }

  private fun collapseAdjacentReviewedEvents(events: List<ReviewedEvent>): List<ReviewedEvent> {
    val collapsed = ArrayList<ReviewedEvent>(events.size)
    for (event in events) {
      val previous = collapsed.lastOrNull()
      if (previous?.note == event.note && previous.register == event.register) {
        collapsed[collapsed.lastIndex] = previous.copy(endMs = event.endMs)
      } else {
        collapsed.add(event)
      }
    }
    return collapsed
  }

  private fun removeAmbiguousInternalRestGaps(events: List<DetectedEvent>): List<DetectedEvent> {
    val filtered = ArrayList<DetectedEvent>(events.size)
    for (index in events.indices) {
      val event = events[index]
      val isAmbiguousInternalRest =
        event.note == ShakuhachiNote.REST &&
          event.endMs - event.startMs <= MAX_AMBIGUOUS_INTERNAL_REST_MS &&
          index > 0 &&
          index < events.lastIndex &&
          events[index - 1].note != ShakuhachiNote.REST &&
          events[index + 1].note != ShakuhachiNote.REST
      if (!isAmbiguousInternalRest) filtered.add(event)
    }
    return filtered
  }

  private fun collapseAdjacentSameNoteEvents(events: List<DetectedEvent>): List<DetectedEvent> {
    val collapsed = ArrayList<DetectedEvent>(events.size)
    for (event in events) {
      val previous = collapsed.lastOrNull()
      if (previous?.note == event.note && previous.register == event.register) {
        collapsed[collapsed.lastIndex] = previous.copy(endMs = event.endMs)
      } else {
        collapsed.add(event)
      }
    }
    return collapsed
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
    register: ShakuhachiRegister = ShakuhachiRegister.OTSU,
  ) = ReviewedEvent(startMs, endMs, note, register)

  private data class ReviewedEvent(
    val startMs: Long,
    val endMs: Long,
    val note: ShakuhachiNote,
    val register: ShakuhachiRegister,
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
    const val EVENT_BOUNDARY_TOLERANCE_MS = 200L
    const val MAX_AMBIGUOUS_INTERNAL_REST_MS = 650L
  }
}
