package com.shaku.hero.audio

import com.shaku.hero.data.JvmAudioFileReader
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.viewmodel.annotationReviewSamples
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class AnnotationReviewBenchmarkTest {
  @Test
  fun reportsMetricsForManifestBackedHumanReviewedClips() {
    val samplesByNumber = annotationReviewSamples.associateBy { sample -> sample.number }
    val observations = ArrayList<BenchmarkObservation>(AnnotationReviewHumanReferenceData.benchmarkReferences.size)
    AnnotationReviewHumanReferenceData.benchmarkReferences.forEach { reference ->
      val sample = checkNotNull(samplesByNumber[reference.reviewNumber])
      val durationMs = sample.endMs - sample.startMs
      val expected = reference.eventsForBenchmark().map { event -> event.toFixedSpanEvent() }
      assertEquals(0L, expected.first().startMs, "Review ${reference.reviewNumber} label starts at clip origin")
      assertEquals(durationMs, expected.last().endMs, "Review ${reference.reviewNumber} label covers fixed clip")

      val transcription = transcribe(reference.reviewNumber, reference.cleanupMode ?: TranscriptionCleanupMode.PRESERVE_EVENTS)
      val actual = transcriptionEvents(transcription).map { event -> event.toFixedSpanEvent() }
      val metrics = FixedSpanTranscriptionMetrics.evaluate(expected, actual, durationMs, BOUNDARY_TOLERANCE_MS)
      observations.add(BenchmarkObservation(sample.sourceFile, metrics))
      println(
        "Review ${reference.reviewNumber} source=${sample.sourceFile} length=1.8-shaku school=${sample.school} " +
          "performer/session=unknown reference=user-edited-generated-visible " +
          "sourceSpan=${sample.startMs}..${sample.endMs}ms clipSha256=${sample.clipSha256} " +
          "events=${expected.size}/${actual.size} " +
          "onset=${formatCounts(metrics.onsetCounts)} " +
          "onset+release=${formatCounts(metrics.onsetAndReleaseCounts)} " +
          "onsetResidual=${formatResidual(metrics.onsetResiduals)} " +
          "releaseResidual=${formatResidual(metrics.releaseResiduals)} " +
          "noteIdentity=${metrics.noteIdentityMatches}/${metrics.noteIdentityCompared}onset-matched " +
          "identityReferenceCoverage=${metrics.noteIdentityMatches}/${expected.size} " +
          "REST TP/FP/FN=${metrics.restTruePositives}/${metrics.restFalsePositives}/${metrics.restFalseNegatives} " +
          "falseVoicingMs=${metrics.falseVoicingDuringRestMs} " +
          "missedVoicingMs=${metrics.missedVoicingDuringNoteMs} " +
          "splits/merges=${metrics.splitCount}/${metrics.mergeCount} F0-cents/octave=n/a",
      )
    }
    observations.groupBy { observation -> observation.sourceFile }.forEach { sourceGroup ->
      val group = sourceGroup.value
      val onsetCounts = aggregateCounts(group) { metrics -> metrics.onsetCounts }
      val intervalCounts = aggregateCounts(group) { metrics -> metrics.onsetAndReleaseCounts }
      val noteIdentityCompared = group.sumOf { observation -> observation.metrics.noteIdentityCompared }
      val noteIdentityMatches = group.sumOf { observation -> observation.metrics.noteIdentityMatches }
      println(
        "Aggregate source=${sourceGroup.key} length=1.8-shaku clips=${group.size} " +
          "onset=${formatCounts(onsetCounts)} onset+release=${formatCounts(intervalCounts)} " +
          "noteIdentity=$noteIdentityMatches/$noteIdentityCompared-onset-matched " +
          "referenceCoverage=$noteIdentityMatches/${onsetCounts.expectedCount}",
      )
    }
  }

  @Test
  fun reportsAutomaticLengthScoringAgainstReviewedClips() {
    val samplesByNumber = annotationReviewSamples.associateBy { sample -> sample.number }
    AnnotationReviewHumanReferenceData.benchmarkReferences.forEach { reference ->
      val sample = checkNotNull(samplesByNumber[reference.reviewNumber])
      val durationMs = sample.endMs - sample.startMs
      val expected = reference.eventsForBenchmark().map { event -> event.toFixedSpanEvent() }
      val cleanupMode = reference.cleanupMode ?: TranscriptionCleanupMode.PRESERVE_EVENTS
      val knownLength = transcribe(reference.reviewNumber, cleanupMode)
      val automatic = transcribe(reference.reviewNumber, cleanupMode, TranscriptionLengthMode.AUTOMATIC)
      val knownMetrics =
        FixedSpanTranscriptionMetrics.evaluate(
          expected,
          transcriptionEvents(knownLength).map { event -> event.toFixedSpanEvent() },
          durationMs,
          BOUNDARY_TOLERANCE_MS,
        )
      val automaticMetrics =
        FixedSpanTranscriptionMetrics.evaluate(
          expected,
          transcriptionEvents(automatic).map { event -> event.toFixedSpanEvent() },
          durationMs,
          BOUNDARY_TOLERANCE_MS,
        )

      println(
        "Automatic-length pilot Review ${reference.reviewNumber}: selected=${automatic.length} " +
          "ambiguous=${automatic.lengthIsAmbiguous} events=${automatic.notes.size} " +
          "candidates=" +
          automatic.lengthCandidates.joinToString { candidate ->
            val tuning = candidate.recordingTuning?.offsetCents?.let { "%.1f".format(Locale.ROOT, it) } ?: "n/a"
            "${candidate.length}:${candidate.matchedFrameCount}/${candidate.totalVoicedFrameCount}" +
              "/${candidate.meanAbsolutePitchErrorCents?.let { "%.1f".format(Locale.ROOT, it) } ?: "n/a"}c" +
              "/tuning=${tuning}c"
          } +
          " onset=${automaticMetrics.onsetCounts.matchedCount}/${automaticMetrics.onsetCounts.expectedCount}" +
          " interval=${automaticMetrics.onsetAndReleaseCounts.matchedCount}/" +
          "${automaticMetrics.onsetAndReleaseCounts.expectedCount}" +
          " identity=${automaticMetrics.noteIdentityMatches}/${automaticMetrics.noteIdentityCompared}" +
          " knownLengthIdentity=${knownMetrics.noteIdentityMatches}/${knownMetrics.noteIdentityCompared}",
      )
    }
  }

  private fun aggregateCounts(
    observations: List<BenchmarkObservation>,
    select: (FixedSpanEvaluation) -> EventDetectionCounts,
  ): EventDetectionCounts {
    val counts = observations.map { observation -> select(observation.metrics) }
    return EventDetectionCounts(
      expectedCount = counts.sumOf { count -> count.expectedCount },
      actualCount = counts.sumOf { count -> count.actualCount },
      matchedCount = counts.sumOf { count -> count.matchedCount },
    )
  }

  private data class BenchmarkObservation(
    val sourceFile: String,
    val metrics: FixedSpanEvaluation,
  )

  @Test
  fun matchesBoundariesOneToOneAndKeepsPitchErrorsSeparate() {
    val result =
      FixedSpanTranscriptionMetrics.evaluate(
        expected =
          listOf(
            event(0L, 300L, ShakuhachiNote.RO),
            event(300L, 600L, ShakuhachiNote.REST),
          ),
        actual =
          listOf(
            event(50L, 350L, ShakuhachiNote.RO),
            event(350L, 650L, ShakuhachiNote.CHI),
            event(700L, 750L, ShakuhachiNote.TSU),
          ),
        durationMs = 750L,
        toleranceMs = 100L,
      )

    assertEquals(EventDetectionCounts(2, 3, 2), result.onsetCounts)
    assertEquals(EventDetectionCounts(2, 3, 2), result.onsetAndReleaseCounts)
    assertEquals(1, result.noteIdentityMatches)
    assertEquals(2, result.noteIdentityCompared)
    assertEquals(0, result.restTruePositives)
    assertEquals(0, result.restFalsePositives)
    assertEquals(1, result.restFalseNegatives)
    assertEquals(300L, result.falseVoicingDuringRestMs)
    assertEquals(50L, result.missedVoicingDuringNoteMs)
    assertEquals(0, result.splitCount)
    assertEquals(0, result.mergeCount)
  }

  @Test
  fun countsOnlySplitsAndMergesWithSubstantialIntervalOverlap() {
    val split =
      FixedSpanTranscriptionMetrics.evaluate(
        expected = listOf(event(0L, 600L, ShakuhachiNote.RO)),
        actual =
          listOf(
            event(0L, 300L, ShakuhachiNote.RO),
            event(300L, 600L, ShakuhachiNote.RO),
          ),
        durationMs = 600L,
        toleranceMs = 100L,
      )
    val merge =
      FixedSpanTranscriptionMetrics.evaluate(
        expected =
          listOf(
            event(0L, 300L, ShakuhachiNote.RO),
            event(300L, 600L, ShakuhachiNote.CHI),
          ),
        actual = listOf(event(0L, 600L, ShakuhachiNote.RO)),
        durationMs = 600L,
        toleranceMs = 100L,
      )

    assertEquals(1, split.splitCount)
    assertEquals(0, split.mergeCount)
    assertEquals(0, merge.splitCount)
    assertEquals(1, merge.mergeCount)
  }

  @Test
  fun onsetMatchesDoNotHideReleaseErrors() {
    val result =
      FixedSpanTranscriptionMetrics.evaluate(
        expected = listOf(event(0L, 100L, ShakuhachiNote.RE)),
        actual = listOf(event(50L, 250L, ShakuhachiNote.RE)),
        durationMs = 300L,
        toleranceMs = 100L,
      )

    assertEquals(1, result.onsetCounts.matchedCount)
    assertEquals(0, result.onsetAndReleaseCounts.matchedCount)
    assertEquals(50.0, result.onsetResiduals?.meanSignedMs)
    assertEquals(150.0, result.releaseResiduals?.meanAbsoluteMs)
  }

  private fun transcribe(
    reviewNumber: Int,
    cleanupMode: TranscriptionCleanupMode,
    lengthSelectionMode: TranscriptionLengthMode = TranscriptionLengthMode.KNOWN_LENGTH,
  ): AudioTranscription =
    AudioFileTranscriber(JvmAudioFileReader()).transcribe(
      filePath = "annotation-audio://annotation-review-${reviewNumber.toString().padStart(2, '0')}.wav",
      preferredLength = ShakuhachiLength.L_1_8,
      bpmOverride = GENERATED_BPM,
      cleanupMode = cleanupMode,
      lengthSelectionMode = lengthSelectionMode,
    )

  private fun transcriptionEvents(transcription: AudioTranscription): List<ReviewedEvent> {
    var cursorMs = transcription.leadingSilenceMs
    val events = ArrayList<ReviewedEvent>(transcription.notes.size + 1)
    if (cursorMs > 0L) {
      events.add(ReviewedEvent(0L, cursorMs, ShakuhachiNote.REST))
    }
    transcription.notes.forEach { note ->
      val startMs = cursorMs
      cursorMs += note.measuredDurationMs ?: note.noteDuration * 15_000L / GENERATED_BPM
      val label = if (note.note == ShakuhachiNote.PHRASE_END) ShakuhachiNote.REST else note.note
      events.add(ReviewedEvent(startMs, cursorMs, label, note.register))
    }
    return events
  }

  private fun ReviewedEvent.toFixedSpanEvent() = FixedSpanEvent(startMs, endMs, note, register)

  private fun event(
    startMs: Long,
    endMs: Long,
    note: ShakuhachiNote,
    register: ShakuhachiRegister = ShakuhachiRegister.OTSU,
  ) = FixedSpanEvent(startMs, endMs, note, register)

  private fun formatCounts(counts: EventDetectionCounts): String =
    "${counts.matchedCount}/${counts.expectedCount}ref/${counts.actualCount}pred " +
      "P=${format(counts.precision)} R=${format(counts.recall)} F1=${format(counts.f1)}"

  private fun formatResidual(summary: EventResidualSummary?): String =
    summary?.let { "n=${it.count},signed=${format(it.meanSignedMs)},MAE=${format(it.meanAbsoluteMs)},max=${it.maxAbsoluteMs}" }
      ?: "n/a"

  private fun format(value: Double): String = String.format(Locale.ROOT, "%.2f", value)

  private companion object {
    const val GENERATED_BPM = 80
    const val BOUNDARY_TOLERANCE_MS = 200L
  }
}
