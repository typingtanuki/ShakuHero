package com.shaku.hero.viewmodel

import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AnnotationReviewTrialTest {
  @Test
  fun fixturesMatchTheIsolatedDesktopTrialIncludingRestsAndMeasuredDurations() {
    assertEquals(
      listOf("0-650:REST", "650-1240:RO", "1240-1810:RE", "1810-3000:REST"),
      signature(ReviewTrialCase.SHORT_NOTE.initialEvents),
    )
    assertEquals(
      listOf("0-650:REST", "650-1100:RO", "1100-1240:TSU", "1240-1810:RE", "1810-3000:REST"),
      signature(ReviewTrialCase.SHORT_NOTE.referenceEvents),
    )
    assertEquals(
      listOf("0-650:REST", "650-1810:TSU", "1810-3000:REST"),
      signature(ReviewTrialCase.REPEATED_NOTE.initialEvents),
    )
    assertEquals(
      listOf("0-650:REST", "650-1210:TSU", "1210-1810:TSU", "1810-3000:REST"),
      signature(ReviewTrialCase.REPEATED_NOTE.referenceEvents),
    )
    assertEquals(
      listOf("0-650:REST", "650-1100:RO", "1100-1460:REST", "1460-1810:RE", "1810-3000:REST"),
      signature(ReviewTrialCase.FALSE_REST.initialEvents),
    )
    assertEquals(
      listOf("0-650:REST", "650-1100:RO", "1100-1460:TSU", "1460-1810:RE", "1810-3000:REST"),
      signature(ReviewTrialCase.FALSE_REST.referenceEvents),
    )
    for (case in ReviewTrialCase.entries) {
      assertEquals("review-trial-${case.id}", case.audioResourceName)
      assertFalse(case.instruction.any { it.isDigit() })
      for (events in listOf(case.initialEvents, case.referenceEvents)) {
        assertEquals(0L, events.first().startMs)
        assertEquals(3000L, events.last().endMs)
        assertTrue(events.zipWithNext().all { (left, right) -> left.endMs == right.startMs })
        for (event in events) {
          val note = event.note ?: continue
          assertEquals(ShakuhachiRegister.OTSU, note.register)
          assertEquals(event.endMs - event.startMs, note.measuredDurationMs)
          assertEquals(
            (((event.endMs - event.startMs) * 80L + 7500L) / 15000L).toInt().coerceAtLeast(1),
            note.noteDuration,
          )
        }
      }
    }
  }

  @Test
  fun activeClockExcludesPreparationAndMultiplePausesButIncludesUndo() {
    var state = AnnotationReviewTrial.start("reviewer", false)
    state = AnnotationReviewTrial.pause(state, 100L)
    assertSame(state, AnnotationReviewTrial.touch(state, 200L))
    state = AnnotationReviewTrial.resume(state, 800L)
    assertNull(state.activeStartedAtMs)
    state = AnnotationReviewTrial.rememberInitialSelection(state, 2)
    state = AnnotationReviewTrial.touch(state, 1000L)
    state = AnnotationReviewTrial.touch(state, 1500L)
    assertEquals(1000L, state.activeStartedAtMs)
    state = AnnotationReviewTrial.pause(state, 2000L)
    assertEquals(1000L, state.elapsedActiveMs)
    assertSame(state, AnnotationReviewTrial.pause(state, 3000L))
    assertSame(state, AnnotationReviewTrial.touch(state, 4000L))
    state = AnnotationReviewTrial.resume(state, 7000L)
    assertSame(state, AnnotationReviewTrial.resume(state, 7500L))
    state = AnnotationReviewTrial.touch(state, 7800L)
    state = AnnotationReviewTrial.captureCorrection(state, state.case.referenceEvents, 8000L)
    assertEquals(ReviewTrialPhase.VERIFY_UNDO, state.phase)
    assertEquals(2000L, state.elapsedActiveMs)
    assertTrue(state.results.isEmpty())
    state = AnnotationReviewTrial.pause(state, 8500L)
    state = AnnotationReviewTrial.resume(state, 12000L)
    state = AnnotationReviewTrial.touch(state, 12500L)
    state = AnnotationReviewTrial.finishUndo(state, state.case.initialEvents, 2, 13000L)
    assertEquals(3500L, state.elapsedActiveMs)
    assertNull(state.activeStartedAtMs)
    assertEquals(3.5, state.results.single().activeSeconds)
    assertEquals(4, state.results.single().actions)
    assertTrue(state.results.single().undoMatches)
  }

  @Test
  fun untouchedPauseResumeAndCaptureNeverStartAClock() {
    var state = AnnotationReviewTrial.start("", false)
    repeat(2) {
      state = AnnotationReviewTrial.pause(state, 1000L + it)
      state = AnnotationReviewTrial.resume(state, 10000L + it)
      assertNull(state.activeStartedAtMs)
    }
    state = AnnotationReviewTrial.captureCorrection(state, state.case.referenceEvents, 20000L)
    assertNull(state.activeStartedAtMs)
    state = AnnotationReviewTrial.pause(state, 30000L)
    state = AnnotationReviewTrial.resume(state, 40000L)
    state = AnnotationReviewTrial.finishUndo(state, state.case.initialEvents, null, 50000L)
    assertEquals(0.0, state.results.single().activeSeconds)
    assertEquals(0, state.results.single().actions)
    assertFalse(state.results.single().undoMatches)
  }

  @Test
  fun undoUsesSelectionBeforeFirstEditRatherThanTheDraftDefault() {
    val start = AnnotationReviewTrial.start("", false)
    val captured = AnnotationReviewTrial.rememberInitialSelection(start, 2)
    assertSame(captured, AnnotationReviewTrial.rememberInitialSelection(captured, 1))
    val corrected = AnnotationReviewTrial.captureCorrection(captured, captured.case.referenceEvents, 0L)
    assertFalse(
      AnnotationReviewTrial
        .finishUndo(corrected, corrected.case.initialEvents, 1, 0L)
        .results
        .single()
        .undoMatches,
    )
    assertTrue(
      AnnotationReviewTrial
        .finishUndo(corrected, corrected.case.initialEvents, 2, 0L)
        .results
        .single()
        .undoMatches,
    )
    assertFalse(
      AnnotationReviewTrial
        .finishUndo(corrected, corrected.case.referenceEvents, 2, 0L)
        .results
        .single()
        .undoMatches,
    )

    val nullSelection = AnnotationReviewTrial.rememberInitialSelection(start, null)
    assertTrue(nullSelection.initialSelectionCaptured)
    assertSame(nullSelection, AnnotationReviewTrial.rememberInitialSelection(nullSelection, 1))
    val nullCorrected = AnnotationReviewTrial.captureCorrection(nullSelection, nullSelection.case.referenceEvents, 0L)
    assertTrue(
      AnnotationReviewTrial
        .finishUndo(nullCorrected, nullCorrected.case.initialEvents, null, 0L)
        .results
        .single()
        .undoMatches,
    )
  }

  @Test
  fun correctionAllowsFiftyMillisecondBoundaryErrorButRequiresExactCountNoteRegisterAndRest() {
    for (case in ReviewTrialCase.entries) {
      val state = AnnotationReviewTrial.start("", false).copy(runIndex = case.ordinal * 2)
      val reference = case.referenceEvents
      assertTrue(score(state, reference))
      assertFalse(score(state, case.initialEvents))
      assertFalse(score(state, reference.drop(1)))
      assertTrue(score(state, changed(reference, 1) { it.copy(startMs = it.startMs + 50L) }))
      assertTrue(score(state, changed(reference, 1) { it.copy(startMs = it.startMs - 50L) }))
      assertTrue(score(state, changed(reference, 1) { it.copy(endMs = it.endMs - 50L) }))
      assertTrue(score(state, changed(reference, 1) { it.copy(endMs = it.endMs + 50L) }))
      assertFalse(score(state, changed(reference, 1) { it.copy(startMs = it.startMs + 51L) }))
      assertFalse(score(state, changed(reference, 1) { it.copy(startMs = it.startMs - 51L) }))
      assertFalse(score(state, changed(reference, 1) { it.copy(endMs = it.endMs - 51L) }))
      assertFalse(score(state, changed(reference, 1) { it.copy(endMs = it.endMs + 51L) }))
      assertFalse(score(state, changed(reference, 1) { it.copy(note = it.note?.copy(register = ShakuhachiRegister.KAN)) }))
      assertFalse(score(state, changed(reference, 1) { it.copy(note = it.note?.copy(note = ShakuhachiNote.CHI)) }))
      assertFalse(score(state, changed(reference, 1) { it.copy(note = null) }))
      assertFalse(score(state, changed(reference, 0) { it.copy(note = reference[1].note) }))
      assertFalse(score(state, AnnotationTimelineEditor.split(reference, 800L)))
    }
  }

  @Test
  fun maximumBoundaryErrorIsFrozenForOrderedEventsAndUndoRemainsExact() {
    val state = AnnotationReviewTrial.rememberInitialSelection(AnnotationReviewTrial.start("", false), 1)
    val reference = state.case.referenceEvents
    val shifted = changed(reference, 1) { it.copy(startMs = it.startMs - 37L, endMs = it.endMs + 50L) }
    val captured = AnnotationReviewTrial.captureCorrection(state, shifted, 100L)
    assertEquals(50L, captured.maxBoundaryErrorMs)
    assertTrue(captured.correctionMatches == true)
    assertSame(captured, AnnotationReviewTrial.captureCorrection(captured, emptyList(), 200L))
    val wrongUndo = changed(state.case.initialEvents, 1) { it.copy(endMs = it.endMs + 1L) }
    val finished = AnnotationReviewTrial.finishUndo(captured, wrongUndo, 1, 300L)
    assertEquals(50L, finished.results.single().maxBoundaryErrorMs)
    assertFalse(finished.results.single().undoMatches)

    val tooFar = changed(reference, 1) { it.copy(startMs = it.startMs - 37L, endMs = it.endMs + 51L) }
    val failed = AnnotationReviewTrial.captureCorrection(state, tooFar, 100L)
    assertEquals(51L, failed.maxBoundaryErrorMs)
    assertFalse(failed.correctionMatches == true)
    val wrongPitch = changed(reference, 1) { it.copy(note = it.note?.copy(register = ShakuhachiRegister.KAN)) }
    val pitchFailed = AnnotationReviewTrial.captureCorrection(state, wrongPitch, 100L)
    assertEquals(0L, pitchFailed.maxBoundaryErrorMs)
    assertFalse(pitchFailed.correctionMatches == true)
    val missingEvent = AnnotationReviewTrial.captureCorrection(state, reference.drop(1), 100L)
    assertNull(missingEvent.maxBoundaryErrorMs)
    assertFalse(missingEvent.correctionMatches == true)
    val missingFinished = AnnotationReviewTrial.finishUndo(missingEvent, state.case.initialEvents, 1, 200L)
    assertNull(missingFinished.results.single().maxBoundaryErrorMs)
    assertTrue(AnnotationReviewTrial.csv(missingFinished).contains(",1,0.0,0,,false,true\r\n"))
  }

  @Test
  fun correctionIgnoresDerivedNoteMetadataButUndoRequiresTheOriginalEvents() {
    val state = AnnotationReviewTrial.rememberInitialSelection(AnnotationReviewTrial.start("", false), 1)
    val reference =
      changed(state.case.referenceEvents, 1) {
        it.copy(note = it.note?.copy(noteDuration = 99, measuredDurationMs = 1L, transcriptionConfidence = 0.1f))
      }
    assertTrue(score(state, reference))
    val captured = AnnotationReviewTrial.captureCorrection(state, reference, 0L)
    val changedOriginal = changed(state.case.initialEvents, 1) { it.copy(note = it.note?.copy(noteDuration = 99)) }
    assertFalse(
      AnnotationReviewTrial
        .finishUndo(captured, changedOriginal, 1, 0L)
        .results
        .single()
        .undoMatches,
    )
  }

  @Test
  fun phaseAndPauseGuardsFreezeTheCapturedVerdictAndCompletedResult() {
    val start = AnnotationReviewTrial.start("", false)
    assertSame(start, AnnotationReviewTrial.next(start))
    assertSame(start, AnnotationReviewTrial.finishUndo(start, start.case.initialEvents, 1, 100L))
    val paused = AnnotationReviewTrial.pause(start, 100L)
    assertSame(paused, AnnotationReviewTrial.captureCorrection(paused, paused.case.referenceEvents, 100L))
    assertSame(paused, AnnotationReviewTrial.rememberInitialSelection(paused, 1))
    val captured = AnnotationReviewTrial.captureCorrection(start, start.case.referenceEvents, 100L)
    assertSame(captured, AnnotationReviewTrial.captureCorrection(captured, emptyList(), 200L))
    assertSame(captured, AnnotationReviewTrial.rememberInitialSelection(captured, 1))
    val undoPaused = AnnotationReviewTrial.pause(captured, 200L)
    assertSame(undoPaused, AnnotationReviewTrial.finishUndo(undoPaused, undoPaused.case.initialEvents, 1, 300L))
    val result = AnnotationReviewTrial.finishUndo(captured, captured.case.initialEvents, 1, 300L)
    assertTrue(result.results.single().correctionMatches)
    assertEquals(ReviewTrialPhase.RESULT, result.phase)
    assertSame(result, AnnotationReviewTrial.finishUndo(result, emptyList(), null, 1000L))
    assertSame(result, AnnotationReviewTrial.captureCorrection(result, emptyList(), 1000L))
    assertSame(result, AnnotationReviewTrial.touch(result, 1000L))
    assertSame(result, AnnotationReviewTrial.pause(result, 1000L))
    assertSame(result, AnnotationReviewTrial.resume(result, 1000L))
  }

  @Test
  fun allSixRunsAreBalancedAndEachRunResetsItsDraftMeasurementState() {
    val normalModes =
      listOf(
        ReviewTrialMode.BASIC,
        ReviewTrialMode.ASSISTED,
        ReviewTrialMode.ASSISTED,
        ReviewTrialMode.BASIC,
        ReviewTrialMode.BASIC,
        ReviewTrialMode.ASSISTED,
      )
    for (reverse in listOf(false, true)) {
      var state = AnnotationReviewTrial.start("reviewer", reverse)
      for (index in 0 until AnnotationReviewTrial.TOTAL_RUNS) {
        assertEquals(index, state.runIndex)
        assertEquals(ReviewTrialCase.entries[index / 2], state.case)
        val expectedMode =
          if (!reverse) {
            normalModes[index]
          } else if (normalModes[index] == ReviewTrialMode.BASIC) {
            ReviewTrialMode.ASSISTED
          } else {
            ReviewTrialMode.BASIC
          }
        assertEquals(expectedMode, state.mode)
        assertEquals("reviewer", state.reviewer)
        assertEquals(reverse, state.reverseOrder)
        assertEquals(index, state.results.size)
        assertEquals(ReviewTrialPhase.EDITING, state.phase)
        assertEquals(0, state.actions)
        assertEquals(0L, state.elapsedActiveMs)
        assertNull(state.activeStartedAtMs)
        assertFalse(state.paused)
        assertFalse(state.initialSelectionCaptured)
        assertNull(state.initialSelection)
        assertNull(state.correctionMatches)
        assertNull(state.maxBoundaryErrorMs)
        state = AnnotationReviewTrial.rememberInitialSelection(state, 1)
        state = AnnotationReviewTrial.touch(state, 100L)
        state = AnnotationReviewTrial.captureCorrection(state, state.case.referenceEvents, 1100L)
        state = AnnotationReviewTrial.finishUndo(state, state.case.initialEvents, 1, 2100L)
        assertEquals(index + 1, state.results.last().order)
        assertEquals(state.case.id, state.results.last().caseId)
        assertEquals(expectedMode, state.results.last().mode)
        assertTrue(state.results.last().correctionMatches)
        assertTrue(state.results.last().undoMatches)
        state = AnnotationReviewTrial.next(state)
      }
      assertEquals(ReviewTrialPhase.COMPLETE, state.phase)
      assertEquals(6, state.results.size)
      assertSame(state, AnnotationReviewTrial.next(state))
      assertSame(state, AnnotationReviewTrial.touch(state, 10000L))
      assertTrue(AnnotationReviewTrial.start("reviewer", reverse).results.isEmpty())
    }
  }

  @Test
  fun csvIdentifiesProtocolAndMetricAndEscapesReviewerWithoutExportingUnfinishedScores() {
    var state = AnnotationReviewTrial.start("A, \"reviewer\"\r\nsecond line", false)
    val header =
      "protocol,action_metric,reviewer,case,mode,order,active_seconds,actions," +
        "max_boundary_error_ms,correction_matches,undo_matches\r\n"
    assertEquals(header, AnnotationReviewTrial.csv(state))
    state = AnnotationReviewTrial.rememberInitialSelection(state, 1)
    state = AnnotationReviewTrial.touch(state, 100L)
    state = AnnotationReviewTrial.captureCorrection(state, state.case.referenceEvents, 1100L)
    assertEquals(header, AnnotationReviewTrial.csv(state))
    state = AnnotationReviewTrial.finishUndo(state, state.case.initialEvents, 1, 2100L)
    assertEquals(
      header + AnnotationReviewTrial.PROTOCOL + "," + AnnotationReviewTrial.ACTION_METRIC +
        ",\"A, \"\"reviewer\"\"\r\nsecond line\",short-note,basic,1,2.0,1,0,true,true\r\n",
      AnnotationReviewTrial.csv(state),
    )
    for (reviewer in listOf("=1+1", "+1", "-1", "@SUM(A1)", "  =1", "\tname", "\rname", "\nname")) {
      assertTrue(AnnotationReviewTrial.csv(state.copy(reviewer = reviewer)).contains(",\"'$reviewer\",short-note,"))
    }
    assertTrue(AnnotationReviewTrial.csv(state.copy(reviewer = "")).contains(",\"\",short-note,"))
    assertTrue(AnnotationReviewTrial.csv(AnnotationReviewTrial.next(state)).contains(",short-note,basic,1,"))
  }

  private fun signature(events: List<AnnotationNoteEvent>): List<String> =
    events.map { "${it.startMs}-${it.endMs}:${it.note?.note?.name ?: "REST"}" }

  private fun score(
    state: ReviewTrialState,
    events: List<AnnotationNoteEvent>,
  ): Boolean = AnnotationReviewTrial.captureCorrection(state, events, 0L).correctionMatches == true

  private fun changed(
    events: List<AnnotationNoteEvent>,
    index: Int,
    transform: (AnnotationNoteEvent) -> AnnotationNoteEvent,
  ): List<AnnotationNoteEvent> = events.mapIndexed { current, event -> if (current == index) transform(event) else event }
}
