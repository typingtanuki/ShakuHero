package com.shaku.hero.audio

import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals

internal data class EvaluationEvent(
  val pitchCents: Double?,
  val durationMs: Double,
)

internal data class EvaluationPair(
  val scoreIndex: Int?,
  val transcriptionIndex: Int?,
)

internal data class TranscriptionEventMetrics(
  val passageStartIndex: Int,
  val passageEventCount: Int,
  val matchedEvents: Int,
  val insertions: Int,
  val deletions: Int,
  val substitutions: Int,
  val precision: Double,
  val recall: Double,
  val f1: Double,
  val expectedPassageDurationMs: Double,
  val transcriptionPassageDurationMs: Double,
  val passageDurationErrorPercent: Double,
  val pitchNoteCountDelta: Int,
  val relativeCentsCompared: Int,
  val relativeCentsMatched: Int,
  val meanAbsoluteRelativeCentsError: Double?,
  val meanAbsoluteDurationErrorPercent: Double?,
  val meanAbsoluteOnsetErrorMs: Double?,
  val alignment: List<EvaluationPair>,
)

/** Test-only score-to-transcription evaluator; rests remain events and pitch is normalized per passage. */
internal object TranscriptionEventEvaluator {
  private const val INSERT_DELETE_COST = 0.75

  fun evaluate(
    score: List<EvaluationEvent>,
    transcription: List<EvaluationEvent>,
    pitchToleranceCents: Double = 100.0,
  ): TranscriptionEventMetrics {
    require(score.isNotEmpty()) { "Score must contain timed events" }
    require(transcription.isNotEmpty()) { "Transcription must contain timed events" }
    require(pitchToleranceCents > 0.0 && pitchToleranceCents.isFinite())
    require(score.all { event -> event.durationMs >= 0.0 && event.durationMs.isFinite() })
    require(transcription.all { event -> event.durationMs >= 0.0 && event.durationMs.isFinite() })

    val countTolerance = max(2, (score.size * 0.1).toInt())
    val minimumWindowSize = minOf(transcription.size, max(1, score.size - countTolerance))
    val maximumWindowSize = minOf(transcription.size, score.size + countTolerance)
    var best: Candidate? = null
    for (windowSize in minimumWindowSize..maximumWindowSize) {
      for (start in 0..transcription.size - windowSize) {
        val window = transcription.subList(start, start + windowSize)
        val candidate = alignWindow(score, window, start, pitchToleranceCents)
        if (best == null || candidate.isBetterThan(best)) best = candidate
      }
    }
    val selected = checkNotNull(best) { "No score/transcription passage window was available" }
    return selected.metrics
  }

  private fun alignWindow(
    score: List<EvaluationEvent>,
    transcription: List<EvaluationEvent>,
    transcriptionStartIndex: Int,
    pitchToleranceCents: Double,
  ): Candidate {
    val scoreRelativePitches = relativePitches(score)
    val transcriptionRelativePitches = relativePitches(transcription)
    val costs = Array(score.size + 1) { DoubleArray(transcription.size + 1) }
    val operations = Array(score.size + 1) { ByteArray(transcription.size + 1) }
    for (scoreIndex in 1..score.size) {
      costs[scoreIndex][0] = scoreIndex * INSERT_DELETE_COST
      operations[scoreIndex][0] = DELETE_SCORE
    }
    for (transcriptionIndex in 1..transcription.size) {
      costs[0][transcriptionIndex] = transcriptionIndex * INSERT_DELETE_COST
      operations[0][transcriptionIndex] = INSERT_TRANSCRIPTION
    }

    for (scoreIndex in 1..score.size) {
      for (transcriptionIndex in 1..transcription.size) {
        val substitution =
          costs[scoreIndex - 1][transcriptionIndex - 1] +
            substitutionCost(
              score[scoreIndex - 1],
              transcription[transcriptionIndex - 1],
              scoreRelativePitches[scoreIndex - 1],
              transcriptionRelativePitches[transcriptionIndex - 1],
              pitchToleranceCents,
            )
        val deletion = costs[scoreIndex - 1][transcriptionIndex] + INSERT_DELETE_COST
        val insertion = costs[scoreIndex][transcriptionIndex - 1] + INSERT_DELETE_COST
        when {
          substitution <= deletion && substitution <= insertion -> {
            costs[scoreIndex][transcriptionIndex] = substitution
            operations[scoreIndex][transcriptionIndex] = SUBSTITUTE_OR_MATCH
          }

          deletion <= insertion -> {
            costs[scoreIndex][transcriptionIndex] = deletion
            operations[scoreIndex][transcriptionIndex] = DELETE_SCORE
          }

          else -> {
            costs[scoreIndex][transcriptionIndex] = insertion
            operations[scoreIndex][transcriptionIndex] = INSERT_TRANSCRIPTION
          }
        }
      }
    }

    val reversedAlignment = mutableListOf<EvaluationPair>()
    var scoreIndex = score.size
    var transcriptionIndex = transcription.size
    while (scoreIndex > 0 || transcriptionIndex > 0) {
      when (operations[scoreIndex][transcriptionIndex]) {
        SUBSTITUTE_OR_MATCH -> {
          reversedAlignment.add(EvaluationPair(scoreIndex - 1, transcriptionStartIndex + transcriptionIndex - 1))
          scoreIndex--
          transcriptionIndex--
        }

        DELETE_SCORE -> {
          reversedAlignment.add(EvaluationPair(scoreIndex - 1, null))
          scoreIndex--
        }

        INSERT_TRANSCRIPTION -> {
          reversedAlignment.add(EvaluationPair(null, transcriptionStartIndex + transcriptionIndex - 1))
          transcriptionIndex--
        }

        else -> error("Invalid event alignment state at $scoreIndex/$transcriptionIndex")
      }
    }
    reversedAlignment.reverse()
    val alignment = reversedAlignment
    val matches =
      alignment.count { pair ->
        val scoreIndex = pair.scoreIndex
        val transcriptionIndex = pair.transcriptionIndex
        if (scoreIndex == null || transcriptionIndex == null) {
          false
        } else {
          val localTranscriptionIndex = transcriptionIndex - transcriptionStartIndex
          isMatch(
            score[scoreIndex],
            transcription[localTranscriptionIndex],
            scoreRelativePitches[scoreIndex],
            transcriptionRelativePitches[localTranscriptionIndex],
            pitchToleranceCents,
          )
        }
      }
    val insertions = alignment.count { pair -> pair.scoreIndex == null }
    val deletions = alignment.count { pair -> pair.transcriptionIndex == null }
    val substitutions =
      alignment.count { pair ->
        val scoreIndexForPair = pair.scoreIndex
        val transcriptionIndexForPair = pair.transcriptionIndex
        if (scoreIndexForPair == null || transcriptionIndexForPair == null) {
          false
        } else {
          val localTranscriptionIndex = transcriptionIndexForPair - transcriptionStartIndex
          !isMatch(
            score[scoreIndexForPair],
            transcription[localTranscriptionIndex],
            scoreRelativePitches[scoreIndexForPair],
            transcriptionRelativePitches[localTranscriptionIndex],
            pitchToleranceCents,
          )
        }
      }
    val precisionDenominator = matches + insertions + substitutions
    val recallDenominator = matches + deletions + substitutions
    val precision = if (precisionDenominator == 0) 0.0 else matches.toDouble() / precisionDenominator
    val recall = if (recallDenominator == 0) 0.0 else matches.toDouble() / recallDenominator
    val f1 = if (precision + recall == 0.0) 0.0 else 2.0 * precision * recall / (precision + recall)
    val relativeErrors = relativePitchErrors(alignment, score, transcription, transcriptionStartIndex)
    val durationErrors = durationErrors(alignment, score, transcription, transcriptionStartIndex)
    val onsetErrors = onsetErrors(alignment, score, transcription, transcriptionStartIndex)
    val expectedPitchCount = score.count { event -> event.pitchCents != null }
    val actualPitchCount = transcription.count { event -> event.pitchCents != null }
    val expectedPassageDurationMs = score.sumOf { event -> event.durationMs }
    val transcriptionPassageDurationMs = transcription.sumOf { event -> event.durationMs }
    val passageDurationErrorPercent =
      if (expectedPassageDurationMs == 0.0) {
        0.0
      } else {
        abs(transcriptionPassageDurationMs - expectedPassageDurationMs) / expectedPassageDurationMs * 100.0
      }
    val metrics =
      TranscriptionEventMetrics(
        passageStartIndex = transcriptionStartIndex,
        passageEventCount = transcription.size,
        matchedEvents = matches,
        insertions = insertions,
        deletions = deletions,
        substitutions = substitutions,
        precision = precision,
        recall = recall,
        f1 = f1,
        expectedPassageDurationMs = expectedPassageDurationMs,
        transcriptionPassageDurationMs = transcriptionPassageDurationMs,
        passageDurationErrorPercent = passageDurationErrorPercent,
        pitchNoteCountDelta = actualPitchCount - expectedPitchCount,
        relativeCentsCompared = relativeErrors.size,
        relativeCentsMatched = relativeErrors.count { error -> error <= pitchToleranceCents },
        meanAbsoluteRelativeCentsError = relativeErrors.averageOrNull(),
        meanAbsoluteDurationErrorPercent = durationErrors.averageOrNull(),
        meanAbsoluteOnsetErrorMs = onsetErrors.averageOrNull(),
        alignment = alignment,
      )
    return Candidate(metrics, costs[score.size][transcription.size], abs(transcription.size - score.size))
  }

  private fun relativePitches(events: List<EvaluationEvent>): List<Double?> {
    val firstPitch = events.firstOrNull { event -> event.pitchCents != null }?.pitchCents
    return events.map { event -> event.pitchCents?.let { pitch -> pitch - (firstPitch ?: pitch) } }
  }

  private fun substitutionCost(
    scoreEvent: EvaluationEvent,
    transcriptionEvent: EvaluationEvent,
    scoreRelativePitch: Double?,
    transcriptionRelativePitch: Double?,
    pitchToleranceCents: Double,
  ): Double =
    if (isMatch(scoreEvent, transcriptionEvent, scoreRelativePitch, transcriptionRelativePitch, pitchToleranceCents)) {
      0.0
    } else {
      1.0
    }

  private fun isMatch(
    scoreEvent: EvaluationEvent,
    transcriptionEvent: EvaluationEvent,
    scoreRelativePitch: Double?,
    transcriptionRelativePitch: Double?,
    pitchToleranceCents: Double,
  ): Boolean =
    when {
      scoreEvent.pitchCents == null && transcriptionEvent.pitchCents == null -> true
      scoreRelativePitch == null || transcriptionRelativePitch == null -> false
      else -> abs(scoreRelativePitch - transcriptionRelativePitch) <= pitchToleranceCents
    }

  private fun relativePitchErrors(
    alignment: List<EvaluationPair>,
    score: List<EvaluationEvent>,
    transcription: List<EvaluationEvent>,
    transcriptionStartIndex: Int,
  ): List<Double> {
    val scoreRelativePitches = relativePitches(score)
    val transcriptionRelativePitches = relativePitches(transcription)
    return alignment.mapNotNull { pair ->
      val scoreIndex = pair.scoreIndex
      val transcriptionIndex = pair.transcriptionIndex
      if (scoreIndex == null || transcriptionIndex == null) {
        null
      } else {
        val expected = scoreRelativePitches[scoreIndex]
        val actual = transcriptionRelativePitches[transcriptionIndex - transcriptionStartIndex]
        if (expected == null || actual == null) null else abs(actual - expected)
      }
    }
  }

  private fun durationErrors(
    alignment: List<EvaluationPair>,
    score: List<EvaluationEvent>,
    transcription: List<EvaluationEvent>,
    transcriptionStartIndex: Int,
  ): List<Double> =
    alignment.mapNotNull { pair ->
      val scoreIndex = pair.scoreIndex
      val transcriptionIndex = pair.transcriptionIndex
      if (scoreIndex == null || transcriptionIndex == null) {
        null
      } else {
        val expectedDuration = score[scoreIndex].durationMs
        val actualDuration = transcription[transcriptionIndex - transcriptionStartIndex].durationMs
        if (expectedDuration <= 0.0) null else abs(actualDuration - expectedDuration) / expectedDuration * 100.0
      }
    }

  private fun onsetErrors(
    alignment: List<EvaluationPair>,
    score: List<EvaluationEvent>,
    transcription: List<EvaluationEvent>,
    transcriptionStartIndex: Int,
  ): List<Double> {
    val scoreStarts = eventStarts(score)
    val transcriptionStarts = eventStarts(transcription)
    val alignedStarts =
      alignment.mapNotNull { pair ->
        val scoreIndex = pair.scoreIndex
        val transcriptionIndex = pair.transcriptionIndex
        if (scoreIndex == null || transcriptionIndex == null) {
          null
        } else {
          scoreStarts[scoreIndex] to transcriptionStarts[transcriptionIndex - transcriptionStartIndex]
        }
      }
    if (alignedStarts.isEmpty()) return emptyList()
    val first = alignedStarts.first()
    val initialOffsetMs = first.second - first.first
    return alignedStarts.map { pair -> abs((pair.second - pair.first) - initialOffsetMs) }
  }

  private fun eventStarts(events: List<EvaluationEvent>): List<Double> {
    val starts = ArrayList<Double>(events.size)
    var elapsedMs = 0.0
    events.forEach { event ->
      starts.add(elapsedMs)
      elapsedMs += event.durationMs
    }
    return starts
  }

  private fun List<Double>.averageOrNull(): Double? = if (isEmpty()) null else average()

  private data class Candidate(
    val metrics: TranscriptionEventMetrics,
    val cost: Double,
    val countDifference: Int,
  ) {
    fun isBetterThan(current: Candidate): Boolean =
      when {
        metrics.matchedEvents != current.metrics.matchedEvents -> metrics.matchedEvents > current.metrics.matchedEvents
        countDifference != current.countDifference -> countDifference < current.countDifference
        cost != current.cost -> cost < current.cost
        else -> metrics.passageStartIndex < current.metrics.passageStartIndex
      }
  }

  private const val SUBSTITUTE_OR_MATCH: Byte = 0
  private const val DELETE_SCORE: Byte = 1
  private const val INSERT_TRANSCRIPTION: Byte = 2
}

class TranscriptionEventEvaluatorTest {
  @Test
  fun selectsTransposedPassageAndCountsAnInsertedNote() {
    val score = listOf(event(0.0), event(200.0), event(400.0), event(700.0))
    val transcription =
      listOf(
        event(1800.0),
        event(500.0),
        event(700.0),
        event(822.0, 120.0),
        event(900.0, 800.0),
        event(1200.0),
      )

    val metrics = TranscriptionEventEvaluator.evaluate(score, transcription)

    assertEquals(1, metrics.passageStartIndex)
    assertEquals(5, metrics.passageEventCount)
    assertEquals(4, metrics.matchedEvents)
    assertEquals(1, metrics.insertions)
    assertEquals(0, metrics.deletions)
    assertEquals(0, metrics.substitutions)
    assertEquals(1, metrics.pitchNoteCountDelta)
    assertEquals(4, metrics.relativeCentsMatched)
    assertEquals(0.0, metrics.meanAbsoluteRelativeCentsError)
  }

  @Test
  fun countsOmissionsAndSubstitutionsSeparately() {
    val score = listOf(event(0.0), event(200.0), event(400.0), event(700.0))
    val omitted = listOf(event(500.0), event(700.0), event(1200.0))
    val substituted = listOf(event(500.0), event(700.0), event(1300.0), event(1200.0))

    val omissionMetrics = TranscriptionEventEvaluator.evaluate(score, omitted)
    val substitutionMetrics = TranscriptionEventEvaluator.evaluate(score, substituted)

    assertEquals(1, omissionMetrics.deletions)
    assertEquals(0, omissionMetrics.insertions)
    assertEquals(0, omissionMetrics.substitutions)
    assertEquals(0, substitutionMetrics.deletions)
    assertEquals(0, substitutionMetrics.insertions)
    assertEquals(1, substitutionMetrics.substitutions)
    assertEquals(4, substitutionMetrics.relativeCentsCompared)
    assertEquals(3, substitutionMetrics.relativeCentsMatched)
    assertEquals(100.0, substitutionMetrics.meanAbsoluteRelativeCentsError ?: error("Missing cents error"), 1e-9)
  }

  @Test
  fun evaluatesARecordingShorterThanTheMinimumPassageWindow() {
    val score = listOf(event(0.0), event(200.0), event(400.0), event(700.0), event(900.0))
    val transcription = listOf(event(500.0), event(1200.0))

    val metrics = TranscriptionEventEvaluator.evaluate(score, transcription)

    assertEquals(2, metrics.passageEventCount)
    assertEquals(2, metrics.matchedEvents)
    assertEquals(3, metrics.deletions)
  }

  @Test
  fun reportsDurationAndRelativeOnsetErrorsOnAlignedEvents() {
    val score = listOf(event(0.0, 400.0), event(200.0, 400.0), event(400.0, 800.0))
    val transcription = listOf(event(900.0, 400.0), event(1100.0, 500.0), event(1300.0, 400.0))

    val metrics = TranscriptionEventEvaluator.evaluate(score, transcription)

    assertEquals(3, metrics.matchedEvents)
    assertEquals(3, metrics.relativeCentsMatched)
    assertEquals(25.0, metrics.meanAbsoluteDurationErrorPercent ?: error("Missing duration error"), 1e-9)
    assertEquals(33.333333333333336, metrics.meanAbsoluteOnsetErrorMs ?: error("Missing onset error"), 1e-9)
    assertEquals(1600.0, metrics.expectedPassageDurationMs)
    assertEquals(1300.0, metrics.transcriptionPassageDurationMs)
    assertEquals(18.75, metrics.passageDurationErrorPercent)
  }

  private fun event(
    pitchCents: Double,
    durationMs: Double = 500.0,
  ) = EvaluationEvent(pitchCents, durationMs)
}
