package com.shaku.hero.viewmodel

import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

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
  fun changingPitchOrRestPreservesTimelineBounds() {
    val source = event(200L, 700L, ShakuhachiNote.RO)

    val changed = AnnotationTimelineEditor.changeNote(listOf(source), 0, ShakuhachiNote.TSU, ShakuhachiRegister.KAN)
    val rest = AnnotationTimelineEditor.changeNote(changed, 0, ShakuhachiNote.REST, ShakuhachiRegister.OTSU)

    assertEquals(200L, changed.single().startMs)
    assertEquals(700L, changed.single().endMs)
    assertEquals(ShakuhachiNote.TSU, changed.single().note?.note)
    assertEquals(ShakuhachiRegister.KAN, changed.single().note?.register)
    assertEquals(500L, changed.single().note?.measuredDurationMs)
    assertEquals(null, rest.single().note)
    assertEquals(200L, rest.single().startMs)
    assertEquals(700L, rest.single().endMs)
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
