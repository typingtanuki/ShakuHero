package com.shaku.hero.audio

import com.shaku.hero.data.JvmAudioFileReader
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.viewmodel.AnnotationNoteEvent
import com.shaku.hero.viewmodel.AnnotationReviewTriage
import com.shaku.hero.viewmodel.AnnotationTimelineEditor
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertTrue

class AnnotationReviewQueuePilotTest {
  @Test
  fun reportsKnownErrorRecallAtFourEventBudgetAgainstSupportOnlyPolicies() {
    val samples =
      AnnotationReviewHumanReferenceData.benchmarkReferences.map { reference ->
        PilotSample(
          reviewNumber = reference.reviewNumber,
          durationMs = if (reference.reviewNumber == 14) 6_400L else 14_000L,
          expectedEvents = reference.eventsForBenchmark(),
          cleanupMode = reference.cleanupMode ?: TranscriptionCleanupMode.PRESERVE_EVENTS,
        )
      }

    var totalKnownErrors = 0
    var totalUnrepresentedMisses = 0
    var queueHits = 0
    var supportWarningHits = 0
    var supportRankHits = 0
    var queueSelections = 0
    var supportWarningSelections = 0
    var supportRankSelections = 0

    samples.forEach { sample ->
      val transcription =
        AudioFileTranscriber(JvmAudioFileReader()).transcribe(
          filePath = "annotation-audio://annotation-review-${sample.reviewNumber.toString().padStart(2, '0')}.wav",
          preferredLength = ShakuhachiLength.L_1_8,
          bpmOverride = 80,
          cleanupMode = sample.cleanupMode,
          lengthSelectionMode = TranscriptionLengthMode.KNOWN_LENGTH,
        )
      val events =
        AnnotationTimelineEditor.fromTranscription(
          notes = transcription.notes,
          bpm = transcription.bpm,
          durationMs = sample.durationMs,
          leadingSilenceMs = transcription.leadingSilenceMs,
          notePitchEstimates = transcription.notePitchEstimates,
        )
      val expected = sample.expectedEvents.map { event -> event.toFixedSpanEvent() }
      val actual = events.map { event -> event.toFixedSpanEvent() }
      val evaluation = FixedSpanTranscriptionMetrics.evaluate(expected, actual, sample.durationMs, EVENT_TOLERANCE_MS)
      val knownErrors = knownErrorTargets(expected, actual, evaluation)
      val queueFlags = AnnotationReviewTriage.prioritize(events, transcription.pitchContour)
      val queueSelection = queueFlags.take(EVENT_BUDGET).map { flag -> flag.eventIndex }
      val queueFlagByIndex = queueFlags.associateBy { flag -> flag.eventIndex }
      val warningSelection =
        events.indices
          .filter { index ->
            val support = events[index].note?.transcriptionConfidence
            support != null && support < LOW_SUPPORT_THRESHOLD
          }.take(EVENT_BUDGET)
      val supportRankSelection =
        events.indices
          .sortedWith(
            compareBy<Int> { index -> events[index].note?.transcriptionConfidence ?: Float.POSITIVE_INFINITY }
              .thenBy { index -> events[index].startMs },
          ).take(EVENT_BUDGET)

      totalKnownErrors += knownErrors.eventIndices.size
      totalUnrepresentedMisses += knownErrors.unrepresentedMisses.size
      queueHits += knownErrors.eventIndices.count { index -> index in queueSelection }
      supportWarningHits += knownErrors.eventIndices.count { index -> index in warningSelection }
      supportRankHits += knownErrors.eventIndices.count { index -> index in supportRankSelection }
      queueSelections += queueSelection.size
      supportWarningSelections += warningSelection.size
      supportRankSelections += supportRankSelection.size

      val errorHits = knownErrors.eventIndices.count { index -> index in queueSelection }
      val warningHits = knownErrors.eventIndices.count { index -> index in warningSelection }
      val supportRankHitsForSample = knownErrors.eventIndices.count { index -> index in supportRankSelection }
      val missedQueueErrors =
        knownErrors.eventDescriptions.entries
          .filter { entry -> entry.key !in queueSelection }
          .joinToString("; ") { entry ->
            val event = events[entry.key]
            "event${entry.key + 1}@${event.startMs}..${event.endMs}ms ${entry.value.joinToString()}"
          }
      val queueOrder =
        queueSelection.joinToString(", ") { index ->
          val reasons = queueFlagByIndex[index]?.reasons?.joinToString("+") { reason -> reason.name } ?: "unknown"
          "${index + 1}:$reasons"
        }

      println(
        "Review ${sample.reviewNumber.toString().padStart(2, '0')} events=${events.size} " +
          "knownErrorEvents=${knownErrors.eventIndices.size} unrepresentedReferenceMisses=${knownErrors.unrepresentedMisses.size} " +
          "queueSelected=${queueSelection.size} queueHits=$errorHits/${knownErrors.eventIndices.size} " +
          "lowSupportWarnings=${warningSelection.size} warningHits=$warningHits/${knownErrors.eventIndices.size} " +
          "supportOnlyTopSelected=${supportRankSelection.size} " +
          "supportOnlyHits=$supportRankHitsForSample/${knownErrors.eventIndices.size} " +
          "queueOrder=[$queueOrder] queueMisses=[$missedQueueErrors]",
      )
    }

    println(
      "Non-blind pilot manifest-backed Reviews 11–15; budget=$EVENT_BUDGET events/clip; tolerance=${EVENT_TOLERANCE_MS}ms; " +
        "knownErrorEvents=$totalKnownErrors unrepresentedReferenceMisses=$totalUnrepresentedMisses " +
        "queue=$queueHits/$totalKnownErrors selected=$queueSelections falseSelections=${queueSelections - queueHits} " +
        "lowSupportWarnings=$supportWarningHits/$totalKnownErrors selected=$supportWarningSelections " +
        "supportOnlyTop=$supportRankHits/$totalKnownErrors " +
        "selected=$supportRankSelections falseSelections=${supportRankSelections - supportRankHits} " +
        "allEventNavigationCoverage=${totalKnownErrors - totalUnrepresentedMisses}/$totalKnownErrors (ceiling, not human audit). " +
        "Reviews 01–02 lack manifest source/hash rows; Review 03 has unresolved human-note versus acoustic-F0 identity. " +
        "All references were edited with generated suggestions visible; reviewer active time is unavailable.",
    )
    assertTrue(
      queueHits > supportRankHits,
      "The reason-based queue should capture more known errors than a support-only top-$EVENT_BUDGET ranking.",
    )
  }

  private fun knownErrorTargets(
    expected: List<FixedSpanEvent>,
    actual: List<FixedSpanEvent>,
    evaluation: FixedSpanEvaluation,
  ): KnownErrorTargets {
    val errorsByEvent = linkedMapOf<Int, MutableList<String>>()
    val matchedExpected = evaluation.onsetPairs.mapTo(HashSet()) { pair -> pair.expectedIndex }
    val matchedActual = evaluation.onsetPairs.mapTo(HashSet()) { pair -> pair.actualIndex }

    fun addError(
      actualIndex: Int,
      detail: String,
    ) {
      errorsByEvent.getOrPut(actualIndex) { ArrayList() }.add(detail)
    }

    evaluation.onsetPairs.forEach { pair ->
      val reference = expected[pair.expectedIndex]
      val prediction = actual[pair.actualIndex]
      if (reference.note != prediction.note || reference.register != prediction.register) {
        addError(
          pair.actualIndex,
          "identity expected=${reference.note}/${reference.register} actual=${prediction.note}/${prediction.register}",
        )
      }
      if (kotlin.math.abs(pair.releaseResidualMs) > EVENT_TOLERANCE_MS) {
        addError(pair.actualIndex, "release delta=${pair.releaseResidualMs}ms")
      }
    }
    actual.indices.filterNot(matchedActual::contains).forEach { actualIndex ->
      val prediction = actual[actualIndex]
      addError(
        actualIndex,
        "unmatched generated ${prediction.note}/${prediction.register} ${prediction.startMs}..${prediction.endMs}ms",
      )
    }

    val unrepresentedMisses = ArrayList<String>()
    expected.indices.filterNot(matchedExpected::contains).forEach { expectedIndex ->
      val reference = expected[expectedIndex]
      val closestOverlap =
        actual.indices.maxByOrNull { actualIndex ->
          overlapMs(reference, actual[actualIndex])
        }
      if (closestOverlap == null || overlapMs(reference, actual[closestOverlap]) == 0L) {
        unrepresentedMisses.add("${reference.note}/${reference.register} ${reference.startMs}..${reference.endMs}ms")
      } else {
        addError(
          closestOverlap,
          "unmatched reference ${reference.note}/${reference.register} ${reference.startMs}..${reference.endMs}ms",
        )
      }
    }
    return KnownErrorTargets(errorsByEvent.mapValues { entry -> entry.value.toList() }, unrepresentedMisses)
  }

  private fun overlapMs(
    first: FixedSpanEvent,
    second: FixedSpanEvent,
  ): Long = (min(first.endMs, second.endMs) - max(first.startMs, second.startMs)).coerceAtLeast(0L)

  private fun AnnotationNoteEvent.toFixedSpanEvent() =
    FixedSpanEvent(
      startMs = startMs,
      endMs = endMs,
      note = note?.note ?: ShakuhachiNote.REST,
      register = note?.register ?: ShakuhachiRegister.OTSU,
    )

  private fun ReviewedEvent.toFixedSpanEvent() = FixedSpanEvent(startMs, endMs, note, register)

  private fun event(
    startMs: Long,
    endMs: Long,
    note: ShakuhachiNote,
    register: ShakuhachiRegister = ShakuhachiRegister.OTSU,
  ) = ReviewedEvent(startMs, endMs, note, register)

  private data class PilotSample(
    val reviewNumber: Int,
    val durationMs: Long,
    val expectedEvents: List<ReviewedEvent>,
    val cleanupMode: TranscriptionCleanupMode = TranscriptionCleanupMode.PRESERVE_EVENTS,
  )

  private data class KnownErrorTargets(
    val eventDescriptions: Map<Int, List<String>>,
    val unrepresentedMisses: List<String>,
  ) {
    val eventIndices: Set<Int> get() = eventDescriptions.keys
  }

  private companion object {
    const val EVENT_BUDGET = 4
    const val EVENT_TOLERANCE_MS = 200L
    const val LOW_SUPPORT_THRESHOLD = 0.5f
  }
}
