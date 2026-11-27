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
        note(ShakuhachiNote.TSU, 1, 30L),
        note(ShakuhachiNote.RO, 3),
      )

    assertEquals(listOf(note(ShakuhachiNote.RO, 8)), mergeBriefPitchExcursions(notes, sixteenthNoteMs = 187.5))
  }

  @Test
  fun filtersByMeasuredTimeInsteadOfBpmQuantizedUnits() {
    val notes =
      listOf(
        note(ShakuhachiNote.RO, 1, 1000L),
        note(ShakuhachiNote.TSU, 2, 60L),
        note(ShakuhachiNote.RO, 1, 1000L),
      )

    assertEquals(listOf(note(ShakuhachiNote.RO, 4, 2060L)), mergeBriefPitchExcursions(notes, sixteenthNoteMs = 187.5))
  }

  @Test
  fun preservesMeasuredExcursionsOverTwoHundredMilliseconds() {
    val notes =
      listOf(
        note(ShakuhachiNote.RO, 4, 1000L),
        note(ShakuhachiNote.TSU, 1, 201L),
        note(ShakuhachiNote.RO, 4, 1000L),
      )

    assertEquals(notes, mergeBriefPitchExcursions(notes, sixteenthNoteMs = 187.5))
  }

  @Test
  fun preservesARealSixteenthNoteBetweenRepeatedPitchesAtFastTempo() {
    val notes =
      listOf(
        note(ShakuhachiNote.RO, 4, 500L),
        note(ShakuhachiNote.TSU, 1),
        note(ShakuhachiNote.RO, 4, 500L),
      )

    assertEquals(notes, mergeBriefPitchExcursions(notes, sixteenthNoteMs = 125.0))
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

    assertEquals(notes, mergeBriefPitchExcursions(notes, sixteenthNoteMs = 187.5))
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
  fun mergesAnInteriorPauseShorterThanHalfAQuarterNoteIntoThePreviousPitch() {
    val notes =
      listOf(
        note(ShakuhachiNote.RO, 4, 500L),
        note(ShakuhachiNote.REST, 2, 249L),
        note(ShakuhachiNote.TSU, 4, 500L),
      )

    val filtered = mergeShortPauses(notes, quarterNoteMs = 500.0)

    assertEquals(listOf(note(ShakuhachiNote.RO, 6, 749L), note(ShakuhachiNote.TSU, 4, 500L)), filtered)
    assertEquals(notes.sumOf { it.measuredDurationMs ?: 0L }, filtered.sumOf { it.measuredDurationMs ?: 0L })
  }

  @Test
  fun preservesAnInteriorPauseLongerThanHalfAQuarterNote() {
    val notes =
      listOf(
        note(ShakuhachiNote.RO, 4, 500L),
        note(ShakuhachiNote.REST, 2, 300L),
        note(ShakuhachiNote.TSU, 4, 500L),
      )

    assertEquals(notes, mergeShortPauses(notes, quarterNoteMs = 500.0))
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

  @Test
  fun preservesVolumeMarkersWhenMergingAShortMeasuredPause() {
    val rampedNote = note(ShakuhachiNote.RO, 4, 100L).copy(volumeFadeCount = 1)
    val notes =
      listOf(
        rampedNote,
        note(ShakuhachiNote.REST, 1, 50L),
        note(ShakuhachiNote.TSU, 4, 500L),
      )

    val merged = mergeShortPauses(notes, quarterNoteMs = 500.0)

    assertEquals(4, merged.first().noteDuration)
    assertEquals(1, merged.first().volumeFadeCount)
    assertEquals(150L, merged.first().measuredDurationMs)
  }

  @Test
  fun mergesAnEighthNoteMeriShiftIntoTheFollowingLongerTone() {
    val notes =
      listOf(
        note(ShakuhachiNote.RO_M, 2, 250L),
        note(ShakuhachiNote.RO, 4, 600L),
      )

    assertEquals(listOf(note(ShakuhachiNote.RO, 6, 850L)), filterShortPitchArtifacts(notes, sixteenthNoteMs = 200.0))
  }

  @Test
  fun mergesMeriShiftIntoFollowingNoteThatIsOnlySlightlyLonger() {
    val notes =
      listOf(
        note(ShakuhachiNote.RO_M, 1, 90L),
        note(ShakuhachiNote.RO, 1, 120L),
      )

    assertEquals(listOf(note(ShakuhachiNote.RO, 2, 210L)), filterShortPitchArtifacts(notes, sixteenthNoteMs = 200.0))
  }

  @Test
  fun mergesDaiMeriShiftsButPreservesDifferentMouthPositionsAndLongMeriNotes() {
    val daiMeriShift =
      listOf(
        note(ShakuhachiNote.TSU_DM, 1, 100L),
        note(ShakuhachiNote.TSU, 4, 800L),
      )
    val differentMouthPosition =
      listOf(
        note(ShakuhachiNote.RO_M, 1, 100L),
        note(ShakuhachiNote.TSU, 4, 800L),
      )
    val longerMeriShift =
      listOf(
        note(ShakuhachiNote.RO_M, 3, 500L),
        note(ShakuhachiNote.RO, 4, 800L),
      )
    val betweenMeriLevels =
      listOf(
        note(ShakuhachiNote.RI_DM, 1, 100L),
        note(ShakuhachiNote.RI_M, 4, 800L),
      )

    assertEquals(listOf(note(ShakuhachiNote.TSU, 5, 900L)), filterShortPitchArtifacts(daiMeriShift, sixteenthNoteMs = 200.0))
    assertEquals(differentMouthPosition, filterShortPitchArtifacts(differentMouthPosition, sixteenthNoteMs = 200.0))
    assertEquals(longerMeriShift, filterShortPitchArtifacts(longerMeriShift, sixteenthNoteMs = 200.0))
    assertEquals(betweenMeriLevels, filterShortPitchArtifacts(betweenMeriLevels, sixteenthNoteMs = 200.0))
  }

  @Test
  fun filtersAShortRegisterChangeBetweenDifferentNotesUsingTheLongerSurroundingTone() {
    val notes =
      listOf(
        note(ShakuhachiNote.RO, 4, 400L, ShakuhachiRegister.OTSU),
        note(ShakuhachiNote.TSU, 2, 180L, ShakuhachiRegister.KAN),
        note(ShakuhachiNote.RE, 6, 600L, ShakuhachiRegister.OTSU),
      )

    assertEquals(
      listOf(
        note(ShakuhachiNote.RO, 4, 400L, ShakuhachiRegister.OTSU),
        note(ShakuhachiNote.RE, 8, 780L, ShakuhachiRegister.OTSU),
      ),
      filterShortPitchArtifacts(notes, sixteenthNoteMs = 100.0),
    )
  }

  @Test
  fun preservesLongRegisterChangesAndShortNotesWithoutMatchingSurroundingRegisters() {
    val longRegisterChange =
      listOf(
        note(ShakuhachiNote.RO, 4, 400L, ShakuhachiRegister.OTSU),
        note(ShakuhachiNote.TSU, 3, 250L, ShakuhachiRegister.KAN),
        note(ShakuhachiNote.RE, 6, 600L, ShakuhachiRegister.OTSU),
      )
    val unmatchedSurroundingRegisters =
      listOf(
        note(ShakuhachiNote.RO, 4, 400L, ShakuhachiRegister.OTSU),
        note(ShakuhachiNote.TSU, 2, 180L, ShakuhachiRegister.KAN),
        note(ShakuhachiNote.RE, 6, 600L, ShakuhachiRegister.KAN),
      )
    val shortSurroundings =
      listOf(
        note(ShakuhachiNote.RO, 1, 100L, ShakuhachiRegister.OTSU),
        note(ShakuhachiNote.TSU, 1, 180L, ShakuhachiRegister.KAN),
        note(ShakuhachiNote.RE, 1, 150L, ShakuhachiRegister.OTSU),
      )

    assertEquals(shortSurroundings, filterShortPitchArtifacts(shortSurroundings, sixteenthNoteMs = 100.0))
    assertEquals(longRegisterChange, filterShortPitchArtifacts(longRegisterChange, sixteenthNoteMs = 100.0))
    assertEquals(
      unmatchedSurroundingRegisters,
      filterShortPitchArtifacts(unmatchedSurroundingRegisters, sixteenthNoteMs = 100.0),
    )
  }

  private fun note(
    pitch: ShakuhachiNote,
    duration: Int,
    measuredDurationMs: Long? = null,
    register: ShakuhachiRegister = ShakuhachiRegister.OTSU,
    volumeFadeCount: Int = 0,
  ) = ShakuhachiNoteWithRegister(
    note = pitch,
    register = register,
    noteDuration = duration,
    volumeFadeCount = volumeFadeCount,
    measuredDurationMs = measuredDurationMs,
  )
}
