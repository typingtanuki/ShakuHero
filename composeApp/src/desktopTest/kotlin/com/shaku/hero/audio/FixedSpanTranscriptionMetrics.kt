package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import kotlin.math.abs

internal data class FixedSpanEvent(
  val startMs: Long,
  val endMs: Long,
  val note: ShakuhachiNote,
  val register: ShakuhachiRegister,
)

internal data class EventDetectionCounts(
  val expectedCount: Int,
  val actualCount: Int,
  val matchedCount: Int,
) {
  val precision: Double = if (actualCount == 0) 0.0 else matchedCount.toDouble() / actualCount
  val recall: Double = if (expectedCount == 0) 0.0 else matchedCount.toDouble() / expectedCount
  val f1: Double = if (precision + recall == 0.0) 0.0 else 2.0 * precision * recall / (precision + recall)
  val falsePositiveCount: Int = actualCount - matchedCount
  val falseNegativeCount: Int = expectedCount - matchedCount
}

internal data class EventBoundaryPair(
  val expectedIndex: Int,
  val actualIndex: Int,
  val onsetResidualMs: Long,
  val releaseResidualMs: Long,
)

internal data class EventResidualSummary(
  val count: Int,
  val meanSignedMs: Double,
  val meanAbsoluteMs: Double,
  val maxAbsoluteMs: Long,
)

internal data class FixedSpanEvaluation(
  val onsetCounts: EventDetectionCounts,
  val onsetAndReleaseCounts: EventDetectionCounts,
  val onsetPairs: List<EventBoundaryPair>,
  val onsetResiduals: EventResidualSummary?,
  val releaseResiduals: EventResidualSummary?,
  val noteIdentityMatches: Int,
  val noteIdentityCompared: Int,
  val restTruePositives: Int,
  val restFalsePositives: Int,
  val restFalseNegatives: Int,
  val falseVoicingDuringRestMs: Long,
  val missedVoicingDuringNoteMs: Long,
  val splitCount: Int,
  val mergeCount: Int,
)

internal object FixedSpanTranscriptionMetrics {
  private const val MATCH: Byte = 1
  private const val SKIP_EXPECTED: Byte = 2
  private const val SKIP_ACTUAL: Byte = 3

  fun evaluate(
    expected: List<FixedSpanEvent>,
    actual: List<FixedSpanEvent>,
    durationMs: Long,
    toleranceMs: Long,
  ): FixedSpanEvaluation {
    require(durationMs > 0L)
    require(toleranceMs >= 0L)
    require(expected.all { event -> event.startMs >= 0L && event.endMs >= event.startMs })
    require(actual.all { event -> event.startMs >= 0L && event.endMs >= event.startMs })

    val onsetPairs = align(expected, actual, toleranceMs, requireReleaseMatch = false)
    val onsetAndReleasePairs = align(expected, actual, toleranceMs, requireReleaseMatch = true)
    val onsetResiduals = onsetPairs.map { pair -> pair.onsetResidualMs }
    val releaseResiduals = onsetPairs.map { pair -> pair.releaseResidualMs }
    val restMatches =
      onsetPairs.count { pair ->
        expected[pair.expectedIndex].note == ShakuhachiNote.REST &&
          actual[pair.actualIndex].note == ShakuhachiNote.REST
      }
    val restReferenceCount = expected.count { event -> event.note == ShakuhachiNote.REST }
    val restTranscriptionCount = actual.count { event -> event.note == ShakuhachiNote.REST }

    return FixedSpanEvaluation(
      onsetCounts = EventDetectionCounts(expected.size, actual.size, onsetPairs.size),
      onsetAndReleaseCounts = EventDetectionCounts(expected.size, actual.size, onsetAndReleasePairs.size),
      onsetPairs = onsetPairs,
      onsetResiduals = summarize(onsetResiduals),
      releaseResiduals = summarize(releaseResiduals),
      noteIdentityMatches =
        onsetPairs.count { pair ->
          val expectedEvent = expected[pair.expectedIndex]
          val actualEvent = actual[pair.actualIndex]
          expectedEvent.note == actualEvent.note && expectedEvent.register == actualEvent.register
        },
      noteIdentityCompared = onsetPairs.size,
      restTruePositives = restMatches,
      restFalsePositives = restTranscriptionCount - restMatches,
      restFalseNegatives = restReferenceCount - restMatches,
      falseVoicingDuringRestMs = voicingConfusionMs(expected, actual, durationMs, falsePositive = true),
      missedVoicingDuringNoteMs = voicingConfusionMs(expected, actual, durationMs, falsePositive = false),
      splitCount =
        expected.count { expectedEvent ->
          actual.count { actualEvent -> overlapDurationMs(expectedEvent, actualEvent) > toleranceMs } > 1
        },
      mergeCount =
        actual.count { actualEvent ->
          expected.count { expectedEvent -> overlapDurationMs(expectedEvent, actualEvent) > toleranceMs } > 1
        },
    )
  }

  private fun align(
    expected: List<FixedSpanEvent>,
    actual: List<FixedSpanEvent>,
    toleranceMs: Long,
    requireReleaseMatch: Boolean,
  ): List<EventBoundaryPair> {
    val matchCounts = Array(expected.size + 1) { IntArray(actual.size + 1) }
    val totalErrors = Array(expected.size + 1) { LongArray(actual.size + 1) }
    val operations = Array(expected.size + 1) { ByteArray(actual.size + 1) }
    for (expectedIndex in 1..expected.size) operations[expectedIndex][0] = SKIP_EXPECTED
    for (actualIndex in 1..actual.size) operations[0][actualIndex] = SKIP_ACTUAL

    for (expectedIndex in 1..expected.size) {
      for (actualIndex in 1..actual.size) {
        var bestMatchCount = matchCounts[expectedIndex - 1][actualIndex]
        var bestTotalError = totalErrors[expectedIndex - 1][actualIndex]
        var bestOperation = SKIP_EXPECTED

        val skipActualMatchCount = matchCounts[expectedIndex][actualIndex - 1]
        val skipActualTotalError = totalErrors[expectedIndex][actualIndex - 1]
        if (isBetter(skipActualMatchCount, skipActualTotalError, bestMatchCount, bestTotalError)) {
          bestMatchCount = skipActualMatchCount
          bestTotalError = skipActualTotalError
          bestOperation = SKIP_ACTUAL
        }

        val expectedEvent = expected[expectedIndex - 1]
        val actualEvent = actual[actualIndex - 1]
        val onsetErrorMs = actualEvent.startMs - expectedEvent.startMs
        val releaseErrorMs = actualEvent.endMs - expectedEvent.endMs
        if (abs(onsetErrorMs) <= toleranceMs && (!requireReleaseMatch || abs(releaseErrorMs) <= toleranceMs)) {
          val matchCount = matchCounts[expectedIndex - 1][actualIndex - 1] + 1
          val totalError =
            totalErrors[expectedIndex - 1][actualIndex - 1] +
              abs(onsetErrorMs) +
              if (requireReleaseMatch) abs(releaseErrorMs) else 0L
          if (isBetter(matchCount, totalError, bestMatchCount, bestTotalError)) {
            bestMatchCount = matchCount
            bestTotalError = totalError
            bestOperation = MATCH
          }
        }

        matchCounts[expectedIndex][actualIndex] = bestMatchCount
        totalErrors[expectedIndex][actualIndex] = bestTotalError
        operations[expectedIndex][actualIndex] = bestOperation
      }
    }

    val reversedPairs = ArrayList<EventBoundaryPair>(matchCounts[expected.size][actual.size])
    var expectedIndex = expected.size
    var actualIndex = actual.size
    while (expectedIndex > 0 || actualIndex > 0) {
      when (operations[expectedIndex][actualIndex]) {
        MATCH -> {
          val expectedEvent = expected[expectedIndex - 1]
          val actualEvent = actual[actualIndex - 1]
          reversedPairs.add(
            EventBoundaryPair(
              expectedIndex = expectedIndex - 1,
              actualIndex = actualIndex - 1,
              onsetResidualMs = actualEvent.startMs - expectedEvent.startMs,
              releaseResidualMs = actualEvent.endMs - expectedEvent.endMs,
            ),
          )
          expectedIndex--
          actualIndex--
        }

        SKIP_EXPECTED -> expectedIndex--
        SKIP_ACTUAL -> actualIndex--
        else -> error("Invalid fixed-span alignment at $expectedIndex,$actualIndex")
      }
    }
    reversedPairs.reverse()
    return reversedPairs
  }

  private fun isBetter(
    candidateMatchCount: Int,
    candidateError: Long,
    bestMatchCount: Int,
    bestError: Long,
  ): Boolean =
    candidateMatchCount > bestMatchCount ||
      (candidateMatchCount == bestMatchCount && candidateError < bestError)

  private fun summarize(residuals: List<Long>): EventResidualSummary? {
    if (residuals.isEmpty()) return null
    return EventResidualSummary(
      count = residuals.size,
      meanSignedMs = residuals.average(),
      meanAbsoluteMs = residuals.sumOf { residual -> abs(residual) }.toDouble() / residuals.size,
      maxAbsoluteMs = residuals.maxOf { residual -> abs(residual) },
    )
  }

  private fun voicingConfusionMs(
    expected: List<FixedSpanEvent>,
    actual: List<FixedSpanEvent>,
    durationMs: Long,
    falsePositive: Boolean,
  ): Long {
    val boundaries = ArrayList<Long>((expected.size + actual.size) * 2 + 2)
    boundaries.add(0L)
    boundaries.add(durationMs)
    expected.forEach { event ->
      boundaries.add(event.startMs.coerceIn(0L, durationMs))
      boundaries.add(event.endMs.coerceIn(0L, durationMs))
    }
    actual.forEach { event ->
      boundaries.add(event.startMs.coerceIn(0L, durationMs))
      boundaries.add(event.endMs.coerceIn(0L, durationMs))
    }
    val sortedBoundaries = boundaries.distinct().sorted()
    var errorDurationMs = 0L
    for (index in 0 until sortedBoundaries.lastIndex) {
      val startMs = sortedBoundaries[index]
      val endMs = sortedBoundaries[index + 1]
      if (startMs == endMs) continue
      val expectedEvent = expected.firstOrNull { event -> event.startMs <= startMs && event.endMs >= endMs } ?: continue
      val actualEvent = actual.firstOrNull { event -> event.startMs <= startMs && event.endMs >= endMs }
      val expectedVoiced = expectedEvent.note != ShakuhachiNote.REST
      val actualVoiced = actualEvent?.note?.let { note -> note != ShakuhachiNote.REST } == true
      if (falsePositive && expectedEvent.note == ShakuhachiNote.REST && actualVoiced) {
        errorDurationMs += endMs - startMs
      }
      if (!falsePositive && expectedVoiced && !actualVoiced) {
        errorDurationMs += endMs - startMs
      }
    }
    return errorDurationMs
  }

  private fun overlapDurationMs(
    first: FixedSpanEvent,
    second: FixedSpanEvent,
  ): Long = (minOf(first.endMs, second.endMs) - maxOf(first.startMs, second.startMs)).coerceAtLeast(0L)
}
