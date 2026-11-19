package com.shaku.hero.viewmodel

import com.shaku.hero.audio.AcousticPitchEstimate
import com.shaku.hero.audio.PitchIdentityAlternative
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AnnotationTimelineEditorTest {
  @Test
  fun transcriptionTimelineKeepsLeadingSilenceAndShiftsFirstNote() {
    val sourceNote =
      ShakuhachiNoteWithRegister(
        note = ShakuhachiNote.RO,
        register = ShakuhachiRegister.OTSU,
        noteDuration = 4,
        measuredDurationMs = 800L,
      )

    val events =
      AnnotationTimelineEditor.fromTranscription(
        notes = listOf(sourceNote),
        bpm = 80,
        durationMs = 1_200L,
        leadingSilenceMs = 400L,
      )

    assertEquals(
      listOf(
        AnnotationNoteEvent(0L, 400L, null),
        AnnotationNoteEvent(400L, 1_200L, sourceNote),
      ),
      events,
    )
  }

  @Test
  fun transcriptionTimelineKeepsAcousticPitchIdentityCandidatesWithTheirEvent() {
    val estimate =
      AcousticPitchEstimate(
        medianFrequencyHz = 440f,
        pitchTableAlternatives =
          listOf(
            PitchIdentityAlternative(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 440f, 0f),
            PitchIdentityAlternative(ShakuhachiNote.RE, ShakuhachiRegister.KAN, 440f, 0f),
          ),
      )
    val note = ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 4, measuredDurationMs = 800L)

    val events =
      AnnotationTimelineEditor.fromTranscription(
        notes = listOf(note),
        bpm = 80,
        durationMs = 1_200L,
        leadingSilenceMs = 400L,
        notePitchEstimates = listOf(estimate),
      )

    assertEquals(estimate, events.last().acousticPitchEstimate)
  }

  @Test
  fun humanScoreTimelineUsesSixteenthDurationsAndAlignsToAudioOffset() {
    val ro = ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 2)
    val rest = ShakuhachiNoteWithRegister(ShakuhachiNote.REST, ShakuhachiRegister.OTSU, noteDuration = 1)
    val tsu = ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, noteDuration = 3)
    val song = ShakuhachiSong(id = "reference", title = "Reference", notes = listOf(ro, rest, tsu))

    val events = AnnotationTimelineEditor.fromScore(song, bpm = 80, startOffsetMs = 400L)

    assertEquals(
      listOf(
        AnnotationNoteEvent(400L, 775L, ro),
        AnnotationNoteEvent(775L, 962L, null),
        AnnotationNoteEvent(962L, 1_525L, tsu),
      ),
      events,
    )
  }

  @Test
  fun gotHumanReferenceRepeatsTheScoreAfterAFiveSecondRest() {
    val notes =
      listOf(
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 2),
        ShakuhachiNoteWithRegister(ShakuhachiNote.REST, ShakuhachiRegister.OTSU, noteDuration = 1),
        ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, noteDuration = 3),
      )
    val song = ShakuhachiSong(id = "sun-warm-embrace", title = "Sun", notes = notes)
    val firstPass = AnnotationTimelineEditor.fromScore(song, bpm = 80, startOffsetMs = 400L)

    val repeated = AnnotationTimelineEditor.fromHumanReference(song, bpm = 80, startOffsetMs = 400L)

    val passShiftMs =
      firstPass.maxOf { event -> event.endMs } - firstPass.minOf { event -> event.startMs } +
        AnnotationTimelineEditor.GOT_ANNOTATION_REST_MS
    val secondPass =
      firstPass.map { event ->
        event.copy(
          startMs = event.startMs + passShiftMs,
          endMs = event.endMs + passShiftMs,
        )
      }
    val expected = firstPass + secondPass

    assertEquals(expected, repeated)
    assertEquals(
      AnnotationTimelineEditor.GOT_ANNOTATION_REST_MS,
      repeated[firstPass.size].startMs - firstPass.maxOf { event -> event.endMs },
    )
  }

  @Test
  fun nonGotHumanReferenceKeepsOneScorePass() {
    val note = ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 2)
    val song = ShakuhachiSong(id = "local-recording", title = "Local recording", notes = listOf(note))

    assertEquals(
      AnnotationTimelineEditor.fromScore(song, bpm = 80, startOffsetMs = 0L),
      AnnotationTimelineEditor.fromHumanReference(song, bpm = 80, startOffsetMs = 0L),
    )
  }

  @Test
  fun splittingAndMergingBoundaryPreservesPitchAndMeasuredDuration() {
    val source = event(0L, 1_000L, ShakuhachiNote.RO, noteDuration = 4)

    val split = AnnotationTimelineEditor.split(listOf(source), 450L)

    assertEquals(2, split.size)
    assertEquals(AnnotationNoteEvent(0L, 450L, source.note?.copy(noteDuration = 2, measuredDurationMs = 450L)), split[0])
    assertEquals(AnnotationNoteEvent(450L, 1_000L, source.note?.copy(noteDuration = 2, measuredDurationMs = 550L)), split[1])

    val merged = AnnotationTimelineEditor.mergeAtBoundary(split, 1)

    assertEquals(listOf(source), merged)
  }

  @Test
  fun splitRejectsBoundaryTooCloseToEitherEdge() {
    val events = listOf(event(0L, 500L, ShakuhachiNote.RE))

    assertSame(events, AnnotationTimelineEditor.split(events, 20L))
    assertSame(events, AnnotationTimelineEditor.split(events, 490L))
    assertSame(events, AnnotationTimelineEditor.split(events, 500L))
  }

  @Test
  fun midpointSplitIsAvailableOnlyWhenBothSegmentsMeetTheMinimumDuration() {
    assertTrue(AnnotationTimelineEditor.canSplitAtMidpoint(listOf(event(0L, 100L, ShakuhachiNote.RO)), 0))
    assertFalse(AnnotationTimelineEditor.canSplitAtMidpoint(listOf(event(0L, 99L, ShakuhachiNote.RO)), 0))
    assertFalse(AnnotationTimelineEditor.canSplitAtMidpoint(listOf(event(0L, 100L, ShakuhachiNote.RO)), 1))
  }

  @Test
  fun changingPitchPreservesTimelineBoundsAndRestCannotBeSelected() {
    val source = event(200L, 700L, ShakuhachiNote.RO)

    val changed = AnnotationTimelineEditor.changeNote(listOf(source), 0, ShakuhachiNote.TSU, ShakuhachiRegister.KAN)
    val unchanged = AnnotationTimelineEditor.changeNote(changed, 0, ShakuhachiNote.REST, ShakuhachiRegister.OTSU)

    assertEquals(200L, changed.single().startMs)
    assertEquals(700L, changed.single().endMs)
    assertEquals(ShakuhachiNote.TSU, changed.single().note?.note)
    assertEquals(ShakuhachiRegister.KAN, changed.single().note?.register)
    assertEquals(500L, changed.single().note?.measuredDurationMs)
    assertSame(changed, unchanged)
  }

  @Test
  fun deletingNoteExtendsPreviousEventAcrossDeletedDuration() {
    val previous = event(0L, 500L, ShakuhachiNote.RO)
    val deleted = event(500L, 1_000L, ShakuhachiNote.TSU)

    val result = AnnotationTimelineEditor.deleteNote(listOf(previous, deleted), eventIndex = 1, bpm = 80)

    assertEquals(
      listOf(
        previous.copy(
          endMs = 1_000L,
          note = previous.note?.copy(noteDuration = 5, measuredDurationMs = 1_000L),
        ),
      ),
      result,
    )
  }

  @Test
  fun deletingNoteAfterRestExtendsTheRestAndCannotDeleteFirstEventOrRest() {
    val rest = AnnotationNoteEvent(0L, 300L, null)
    val note = event(300L, 700L, ShakuhachiNote.RO)
    val events = listOf(rest, note)
    val restEvents = listOf(rest, rest.copy(startMs = 300L))

    assertEquals(listOf(rest.copy(endMs = 700L)), AnnotationTimelineEditor.deleteNote(events, 1, bpm = 80))
    assertSame(events, AnnotationTimelineEditor.deleteNote(events, 0, bpm = 80))
    assertSame(restEvents, AnnotationTimelineEditor.deleteNote(restEvents, 1, bpm = 80))
  }

  @Test
  fun boundaryShiftsMoveAdjacentEventsByOneSixtyFourthNote() {
    val rest = AnnotationNoteEvent(0L, 500L, null)
    val note = event(500L, 1_000L, ShakuhachiNote.RO)

    val shiftedStart = AnnotationTimelineEditor.shiftStart(listOf(rest, note), 1, direction = -1)
    val shiftedEnd = AnnotationTimelineEditor.shiftEnd(listOf(rest, note), 0, direction = 1, durationMs = 1_000L)

    assertEquals(453L, shiftedStart[0].endMs)
    assertEquals(453L, shiftedStart[1].startMs)
    assertEquals(547L, shiftedEnd[0].endMs)
    assertEquals(547L, shiftedEnd[1].startMs)
  }

  @Test
  fun boundaryShiftsRespectMinimumDurationAndRecordingBounds() {
    val shortRest = AnnotationNoteEvent(0L, 80L, null)
    val note = event(80L, 150L, ShakuhachiNote.RO)
    val events = listOf(shortRest, note)

    assertSame(events, AnnotationTimelineEditor.shiftStart(events, 1, direction = -1))
    assertSame(events, AnnotationTimelineEditor.shiftEnd(events, 1, direction = 1, durationMs = 150L))
  }

  @Test
  fun exactBoundsPreserveMillisecondsAndRejectOverlaps() {
    val previous = event(0L, 250L, ShakuhachiNote.RO)
    val selected = event(250L, 600L, ShakuhachiNote.TSU)
    val next = event(600L, 900L, ShakuhachiNote.CHI)
    val events = listOf(previous, selected, next)

    val edited = AnnotationTimelineEditor.setBounds(events, 1, 275L, 575L, durationMs = 1_000L)

    assertEquals(275L, edited[1].startMs)
    assertEquals(575L, edited[1].endMs)
    assertEquals(300L, edited[1].note?.measuredDurationMs)
    assertSame(events, AnnotationTimelineEditor.setBounds(events, 1, 225L, 575L, durationMs = 1_000L))
    assertSame(events, AnnotationTimelineEditor.setBounds(events, 1, 275L, 625L, durationMs = 1_000L))
    assertSame(events, AnnotationTimelineEditor.setBounds(events, 1, 275L, 1_025L, durationMs = 1_000L))
  }

  @Test
  fun markingEventAsRestPreservesExactBounds() {
    val selected = event(125L, 375L, ShakuhachiNote.RO)
    val events = listOf(selected)

    val edited = AnnotationTimelineEditor.setRest(events, 0)

    assertEquals(selected.copy(note = null), edited.single())
    assertSame(edited, AnnotationTimelineEditor.setRest(edited, 0))
  }

  private fun event(
    startMs: Long,
    endMs: Long,
    note: ShakuhachiNote,
    noteDuration: Int = 2,
  ): AnnotationNoteEvent =
    AnnotationNoteEvent(
      startMs = startMs,
      endMs = endMs,
      note =
        ShakuhachiNoteWithRegister(
          note = note,
          register = ShakuhachiRegister.OTSU,
          noteDuration = noteDuration,
          measuredDurationMs = endMs - startMs,
        ),
    )
}
