package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals

class TranscriptionArtifactFilterTest {
  @Test
  fun mergesOneUnitPitchExcursionBetweenRepeatedSustainedPitches() {
    val notes =
      listOf(
        note(ShakuhachiNote.RO, 4),
        note(ShakuhachiNote.TSU, 1),
        note(ShakuhachiNote.RO, 3),
      )

    assertEquals(listOf(note(ShakuhachiNote.RO, 8)), mergeBriefPitchExcursions(notes))
  }

  @Test
  fun filtersByMeasuredTimeInsteadOfBpmQuantizedUnits() {
    val notes =
      listOf(
        note(ShakuhachiNote.RO, 1, 1000L),
        note(ShakuhachiNote.TSU, 2, 150L),
        note(ShakuhachiNote.RO, 1, 1000L),
      )

    assertEquals(listOf(note(ShakuhachiNote.RO, 4, 2150L)), mergeBriefPitchExcursions(notes))
  }

  @Test
  fun preservesMeasuredExcursionsOverTwoHundredMilliseconds() {
    val notes =
      listOf(
        note(ShakuhachiNote.RO, 4, 1000L),
        note(ShakuhachiNote.TSU, 1, 201L),
        note(ShakuhachiNote.RO, 4, 1000L),
      )

    assertEquals(notes, mergeBriefPitchExcursions(notes))
  }

  @Test
  fun preservesLongerExcursionsAndOnesNotBetweenMatchingPitches() {
    val notes =
      listOf(
        note(ShakuhachiNote.RO, 4),
        note(ShakuhachiNote.TSU, 2),
        note(ShakuhachiNote.RO, 4),
        note(ShakuhachiNote.TSU, 1),
        note(ShakuhachiNote.RE, 4),
      )

    assertEquals(notes, mergeBriefPitchExcursions(notes))
  }

  @Test
  fun removesOnlyVeryBriefDifferentPitchBetweenDifferentSustainedNotes() {
    val notes =
      listOf(
        note(ShakuhachiNote.RO, 4, 500L),
        note(ShakuhachiNote.TSU, 1, 60L),
        note(ShakuhachiNote.RE, 4, 500L),
      )

    assertEquals(
      listOf(note(ShakuhachiNote.RO, 4, 500L), note(ShakuhachiNote.RE, 4, 560L)),
      removeShortTransitionOrnaments(notes, expectedQuarterNoteMs = 600.0),
    )
  }

  @Test
  fun preservesBriefTransitionPitchThatCanBeARealNote() {
    val notes =
      listOf(
        note(ShakuhachiNote.RO, 4, 500L),
        note(ShakuhachiNote.TSU, 1, 150L),
        note(ShakuhachiNote.RE, 4, 500L),
      )

    assertEquals(notes, removeShortTransitionOrnaments(notes, expectedQuarterNoteMs = 600.0))
  }

  @Test
  fun removesNotesShorterThanASixteenthUsingAnObservedQuarterNoteAnchor() {
    val notes =
      listOf(
        note(ShakuhachiNote.RO, 3, 500L),
        note(ShakuhachiNote.TSU, 1, 100L),
        note(ShakuhachiNote.RE, 3, 500L),
      )

    val filtered = removeSubSixteenthOrnaments(notes, expectedQuarterNoteMs = 600.0)

    assertEquals(listOf(ShakuhachiNote.RO, ShakuhachiNote.RE), filtered.map { it.note })
    assertEquals(listOf(4, 3), filtered.map { it.noteDuration })
    assertEquals(listOf(600L, 500L), filtered.map { it.measuredDurationMs })
  }

  @Test
  fun preservesExactlyOneSixteenthAndAbsorbsLeadingOrnamentsIntoTheNextNote() {
    val notes =
      listOf(
        note(ShakuhachiNote.TSU, 1, 100L),
        note(ShakuhachiNote.RO, 3, 500L),
        note(ShakuhachiNote.HI, 1, 125L),
        note(ShakuhachiNote.RE, 3, 500L),
      )

    val filtered = removeSubSixteenthOrnaments(notes, expectedQuarterNoteMs = 600.0)

    assertEquals(listOf(ShakuhachiNote.RO, ShakuhachiNote.HI, ShakuhachiNote.RE), filtered.map { it.note })
    assertEquals(listOf(4, 1, 3), filtered.map { it.noteDuration })
    assertEquals(listOf(600L, 125L, 500L), filtered.map { it.measuredDurationMs })
  }

  @Test
  fun replacesAnUnanchoredSubSixteenthPitchWithRest() {
    val filtered = removeSubSixteenthOrnaments(listOf(note(ShakuhachiNote.TSU, 1, 100L)), expectedQuarterNoteMs = 500.0)

    assertEquals(ShakuhachiNote.REST, filtered.single().note)
    assertEquals(100L, filtered.single().measuredDurationMs)
  }

  @Test
  fun mergesAnInteriorPauseShorterThanAQuarterNoteIntoThePreviousPitch() {
    val notes =
      listOf(
        note(ShakuhachiNote.RO, 4, 500L),
        note(ShakuhachiNote.REST, 4, 499L),
        note(ShakuhachiNote.TSU, 4, 500L),
      )

    val filtered = mergeShortPauses(notes, quarterNoteMs = 500.0)

    assertEquals(listOf(note(ShakuhachiNote.RO, 8, 999L), note(ShakuhachiNote.TSU, 4, 500L)), filtered)
    assertEquals(notes.sumOf { it.measuredDurationMs ?: 0L }, filtered.sumOf { it.measuredDurationMs ?: 0L })
  }

  @Test
  fun preservesAnInteriorPauseExactlyOneQuarterNoteLong() {
    val notes =
      listOf(
        note(ShakuhachiNote.RO, 4, 500L),
        note(ShakuhachiNote.REST, 4, 500L),
        note(ShakuhachiNote.TSU, 4, 500L),
      )

    assertEquals(notes, mergeShortPauses(notes, quarterNoteMs = 500.0))
  }

  private fun note(
    pitch: ShakuhachiNote,
    duration: Int,
    measuredDurationMs: Long? = null,
  ) = ShakuhachiNoteWithRegister(
    note = pitch,
    register = ShakuhachiRegister.OTSU,
    noteDuration = duration,
    measuredDurationMs = measuredDurationMs,
  )
}
