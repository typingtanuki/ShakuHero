package com.shaku.hero.viewmodel

import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.abs

/** Identical source and draft fixtures for both control modes, not historical APKs. */
enum class ReviewTrialCase(
  val id: String,
  val title: String,
  val instruction: String,
  val audioResourceName: String,
  val initialEvents: List<AnnotationNoteEvent>,
  val referenceEvents: List<AnnotationNoteEvent>,
) {
  SHORT_NOTE(
    id = "short-note",
    title = "Short note",
    instruction = "Listen for the short note between Ro and Re, then correct the annotation.",
    audioResourceName = "review-trial-short-note",
    initialEvents = trialEvents(trialEvent(650, 1240, ShakuhachiNote.RO), trialEvent(1240, 1810, ShakuhachiNote.RE)),
    referenceEvents =
      trialEvents(
        trialEvent(650, 1100, ShakuhachiNote.RO),
        trialEvent(1100, 1240, ShakuhachiNote.TSU),
        trialEvent(1240, 1810, ShakuhachiNote.RE),
      ),
  ),
  REPEATED_NOTE(
    id = "repeated-note",
    title = "Repeated note",
    instruction = "Listen for the repeated Tsu articulation, then correct the annotation.",
    audioResourceName = "review-trial-repeated-note",
    initialEvents = trialEvents(trialEvent(650, 1810, ShakuhachiNote.TSU)),
    referenceEvents = trialEvents(trialEvent(650, 1210, ShakuhachiNote.TSU), trialEvent(1210, 1810, ShakuhachiNote.TSU)),
  ),
  FALSE_REST(
    id = "false-rest",
    title = "False rest",
    instruction = "Listen to the apparent rest between Ro and Re, then correct the annotation.",
    audioResourceName = "review-trial-false-rest",
    initialEvents =
      trialEvents(
        trialEvent(650, 1100, ShakuhachiNote.RO),
        trialEvent(1100, 1460, null),
        trialEvent(1460, 1810, ShakuhachiNote.RE),
      ),
    referenceEvents =
      trialEvents(
        trialEvent(650, 1100, ShakuhachiNote.RO),
        trialEvent(1100, 1460, ShakuhachiNote.TSU),
        trialEvent(1460, 1810, ShakuhachiNote.RE),
      ),
  ),
}

private fun trialEvents(vararg notes: AnnotationNoteEvent): List<AnnotationNoteEvent> =
  listOf(AnnotationNoteEvent(0L, 650L, null), *notes, AnnotationNoteEvent(1810L, 3000L, null))

private fun trialEvent(
  startMs: Long,
  endMs: Long,
  note: ShakuhachiNote?,
): AnnotationNoteEvent =
  AnnotationNoteEvent(
    startMs = startMs,
    endMs = endMs,
    note =
      note?.let {
        ShakuhachiNoteWithRegister(
          note = it,
          register = ShakuhachiRegister.OTSU,
          noteDuration = (((endMs - startMs) * 80L + 7500L) / 15000L).toInt().coerceAtLeast(1),
          measuredDurationMs = endMs - startMs,
        )
      },
  )

/** BASIC hides only Loop span and Split at playhead in the same current build. */
enum class ReviewTrialMode {
  BASIC,
  ASSISTED,
}

enum class ReviewTrialPhase {
  EDITING,
  VERIFY_UNDO,
  RESULT,
  COMPLETE,
}

data class ReviewTrialResult(
  val caseId: String,
  val mode: ReviewTrialMode,
  val order: Int,
  val activeSeconds: Double,
  val actions: Int,
  val correctionMatches: Boolean,
  val undoMatches: Boolean,
  val maxBoundaryErrorMs: Long? = null,
)

data class ReviewTrialState(
  val reviewer: String,
  val reverseOrder: Boolean,
  val runIndex: Int = 0,
  val phase: ReviewTrialPhase = ReviewTrialPhase.EDITING,
  val paused: Boolean = false,
  val actions: Int = 0,
  val elapsedActiveMs: Long = 0L,
  val activeStartedAtMs: Long? = null,
  val results: List<ReviewTrialResult> = emptyList(),
  val initialSelection: Int? = null,
  val correctionMatches: Boolean? = null,
  val initialSelectionCaptured: Boolean = false,
  val maxBoundaryErrorMs: Long? = null,
) {
  val case: ReviewTrialCase
    get() = ReviewTrialCase.entries[runIndex / 2]

  val mode: ReviewTrialMode
    get() {
      val assisted = ((runIndex % 2 == 1) != (runIndex / 2 % 2 == 1)) != reverseOrder
      return if (assisted) ReviewTrialMode.ASSISTED else ReviewTrialMode.BASIC
    }
}

/** Memory-only, deterministic protocol state; the caller supplies monotonic timestamps. */
object AnnotationReviewTrial {
  const val TOTAL_RUNS = 6
  const val PROTOCOL = "same-build-controls-v1"
  const val ACTION_METRIC = "app-touch-gestures-including-trial-controls-excluding-ime-keystrokes"
  const val CORRECTION_TOLERANCE_MS = 50L

  fun start(
    reviewer: String,
    reverseOrder: Boolean,
  ): ReviewTrialState = ReviewTrialState(reviewer = reviewer, reverseOrder = reverseOrder)

  fun touch(
    state: ReviewTrialState,
    nowMs: Long,
  ): ReviewTrialState {
    if (!state.acceptsEdits() || state.paused) return state
    return state.copy(actions = state.actions + 1, activeStartedAtMs = state.activeStartedAtMs ?: nowMs)
  }

  fun rememberInitialSelection(
    state: ReviewTrialState,
    selection: Int?,
  ): ReviewTrialState {
    if (state.phase != ReviewTrialPhase.EDITING || state.paused || state.initialSelectionCaptured) return state
    return state.copy(initialSelection = selection, initialSelectionCaptured = true)
  }

  fun pause(
    state: ReviewTrialState,
    nowMs: Long,
  ): ReviewTrialState {
    if (!state.acceptsEdits() || state.paused) return state
    return state.copy(paused = true, elapsedActiveMs = elapsedAt(state, nowMs), activeStartedAtMs = null)
  }

  fun resume(
    state: ReviewTrialState,
    nowMs: Long,
  ): ReviewTrialState {
    if (!state.acceptsEdits() || !state.paused) return state
    return state.copy(paused = false, activeStartedAtMs = if (state.actions > 0) nowMs else null)
  }

  fun captureCorrection(
    state: ReviewTrialState,
    events: List<AnnotationNoteEvent>,
    nowMs: Long,
  ): ReviewTrialState {
    if (state.phase != ReviewTrialPhase.EDITING || state.paused) return state
    val maxBoundaryErrorMs = maxBoundaryError(events, state.case.referenceEvents)
    return state.copy(
      elapsedActiveMs = elapsedAt(state, nowMs),
      phase = ReviewTrialPhase.VERIFY_UNDO,
      correctionMatches = matchesReference(events, state.case.referenceEvents, maxBoundaryErrorMs),
      maxBoundaryErrorMs = maxBoundaryErrorMs,
      activeStartedAtMs = state.activeStartedAtMs?.let { nowMs },
    )
  }

  fun finishUndo(
    state: ReviewTrialState,
    events: List<AnnotationNoteEvent>,
    selection: Int?,
    nowMs: Long,
  ): ReviewTrialState {
    if (state.phase != ReviewTrialPhase.VERIFY_UNDO || state.paused) return state
    val elapsedMs = elapsedAt(state, nowMs)
    val result =
      ReviewTrialResult(
        caseId = state.case.id,
        mode = state.mode,
        order = state.runIndex + 1,
        activeSeconds = elapsedMs / 1000.0,
        actions = state.actions,
        correctionMatches = state.correctionMatches == true,
        undoMatches = state.initialSelectionCaptured && selection == state.initialSelection && events == state.case.initialEvents,
        maxBoundaryErrorMs = state.maxBoundaryErrorMs,
      )
    return state.copy(
      phase = ReviewTrialPhase.RESULT,
      elapsedActiveMs = elapsedMs,
      activeStartedAtMs = null,
      results = state.results + result,
    )
  }

  fun next(state: ReviewTrialState): ReviewTrialState {
    if (state.phase != ReviewTrialPhase.RESULT) return state
    if (state.runIndex + 1 == TOTAL_RUNS) return state.copy(phase = ReviewTrialPhase.COMPLETE)
    return ReviewTrialState(
      reviewer = state.reviewer,
      reverseOrder = state.reverseOrder,
      runIndex = state.runIndex + 1,
      results = state.results,
    )
  }

  fun csv(state: ReviewTrialState): String =
    buildString {
      append(
        "protocol,action_metric,reviewer,case,mode,order,active_seconds,actions," +
          "max_boundary_error_ms,correction_matches,undo_matches\r\n",
      )
      for (result in state.results) {
        append(PROTOCOL)
        append(',')
        append(ACTION_METRIC)
        append(',')
        append(csvReviewer(state.reviewer))
        append(',')
        append(result.caseId)
        append(',')
        append(result.mode.name.lowercase())
        append(',')
        append(result.order)
        append(',')
        append(result.activeSeconds)
        append(',')
        append(result.actions)
        append(',')
        result.maxBoundaryErrorMs?.let { append(it) }
        append(',')
        append(result.correctionMatches)
        append(',')
        append(result.undoMatches)
        append("\r\n")
      }
    }

  private fun csvReviewer(reviewer: String): String {
    // CSV quoting alone does not prevent a spreadsheet from interpreting a reviewer as a formula.
    val formula =
      when (reviewer.firstOrNull { !it.isWhitespace() }) {
        '=', '+', '-', '@' -> true
        else -> false
      }
    val leadingControl =
      when (reviewer.firstOrNull()) {
        '\t', '\r', '\n' -> true
        else -> false
      }
    val safe = if (formula || leadingControl) "'$reviewer" else reviewer
    return "\"${safe.replace("\"", "\"\"")}\""
  }

  private fun ReviewTrialState.acceptsEdits(): Boolean = phase == ReviewTrialPhase.EDITING || phase == ReviewTrialPhase.VERIFY_UNDO

  private fun elapsedAt(
    state: ReviewTrialState,
    nowMs: Long,
  ): Long = state.elapsedActiveMs + (state.activeStartedAtMs?.let { (nowMs - it).coerceAtLeast(0L) } ?: 0L)

  private fun maxBoundaryError(
    events: List<AnnotationNoteEvent>,
    reference: List<AnnotationNoteEvent>,
  ): Long? {
    if (events.size != reference.size) return null
    var maximum = 0L
    for (index in events.indices) {
      maximum =
        maxOf(
          maximum,
          abs(events[index].startMs - reference[index].startMs),
          abs(events[index].endMs - reference[index].endMs),
        )
    }
    return maximum
  }

  private fun matchesReference(
    events: List<AnnotationNoteEvent>,
    reference: List<AnnotationNoteEvent>,
    maxBoundaryErrorMs: Long?,
  ): Boolean =
    maxBoundaryErrorMs != null &&
      maxBoundaryErrorMs <= CORRECTION_TOLERANCE_MS &&
      events.indices.all { index ->
        val actual = events[index]
        val expected = reference[index]
        actual.note?.note == expected.note?.note && actual.note?.register == expected.note?.register
      }
}
