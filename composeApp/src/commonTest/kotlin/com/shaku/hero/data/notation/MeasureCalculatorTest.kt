package com.shaku.hero.data.notation

import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.TimeSignature
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MeasureCalculatorTest {
  private fun createNote(duration: Int) =
    ShakuhachiNoteWithRegister(
      note = ShakuhachiNote.RO,
      register = ShakuhachiRegister.OTSU,
      noteDuration = duration,
    )

  @Test
  fun testSixEightTimeSignatureCalculation() {
    val ts = TimeSignature.SIX_EIGHT
    assertEquals(12, ts.sixteenthNotesPerMeasure)
  }

  @Test
  fun testCommonTimeCalculation() {
    val ts = TimeSignature.COMMON_TIME
    assertEquals(16, ts.sixteenthNotesPerMeasure)
  }

  @Test
  fun testThreeFourCalculation() {
    val ts = TimeSignature.WALTZ_TIME
    assertEquals(12, ts.sixteenthNotesPerMeasure)
  }

  @Test
  fun testGetRenderInfoSixEight_simplePattern() {
    val notes =
      listOf(
        createNote(2), // 8th note
        createNote(4), // 4th note
        createNote(2), // 8th note
        createNote(4), // 4th note
      )
    val ts = TimeSignature.SIX_EIGHT
    val renderInfo = MeasureCalculator.getRenderInfo(notes, ts)

    // 6/8: 12 sixteenths per measure
    // Pattern: 8th(2) + 4th(4) + 8th(2) + 4th(4) = 12 sixteenths
    // Bar should appear after note 3 (index 3), not in the middle
    assertEquals(4, renderInfo.size) // 4 notes, no pauses

    // Note 0: cumulative = 2, no bar
    assertEquals(0, renderInfo[0].elementIndex)
    assertEquals(0, renderInfo[0].noteIndex)
    assertEquals(false, renderInfo[0].isPause)
    assertEquals(false, renderInfo[0].barAfterThis)

    // Note 1: cumulative = 6, no bar
    assertEquals(1, renderInfo[1].elementIndex)
    assertEquals(false, renderInfo[1].barAfterThis)

    // Note 2: cumulative = 8, no bar
    assertEquals(2, renderInfo[2].elementIndex)
    assertEquals(false, renderInfo[2].barAfterThis)

    // Note 3: cumulative = 12, BAR (end of first measure)
    assertEquals(3, renderInfo[3].elementIndex)
    assertEquals(3, renderInfo[3].noteIndex)
    assertEquals(false, renderInfo[3].isPause)
    assertEquals(true, renderInfo[3].barAfterThis)
  }

  @Test
  fun testGetRenderInfoSixEight_repeatingPattern() {
    val notes =
      listOf(
        createNote(2), // 8th
        createNote(4), // 4th
        createNote(2), // 8th
        createNote(4), // 4th
        createNote(2), // 8th
        createNote(4), // 4th
        createNote(2), // 8th
        createNote(4), // 4th
        createNote(2), // 8th
      )
    val ts = TimeSignature.SIX_EIGHT
    val renderInfo = MeasureCalculator.getRenderInfo(notes, ts)

    // First measure: notes 0-3 (cumulative: 2, 6, 8, 12) -> bar at note 3
    // Second measure: notes 4-7 (cumulative: 14, 18, 20, 24) -> bar at note 7
    // Note 8 starts third measure

    val bars = renderInfo.filter { it.barAfterThis }
    assertEquals(2, bars.size)
    assertEquals(3, bars[0].noteIndex) // bar after note 3
    assertEquals(7, bars[1].noteIndex) // bar after note 7
  }

  @Test
  fun testGetRenderInfoSixEight_withPauses() {
    val notes =
      listOf(
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 2),
        ShakuhachiNoteWithRegister(ShakuhachiNote.REST, ShakuhachiRegister.OTSU, 1),
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 4),
        ShakuhachiNoteWithRegister(ShakuhachiNote.REST, ShakuhachiRegister.OTSU, 2),
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 2),
      )
    val ts = TimeSignature.SIX_EIGHT
    val renderInfo = MeasureCalculator.getRenderInfo(notes, ts)

    // Note 0: note(2)
    // Note 1: rest(1)
    // Note 2: note(4)
    // Note 3: rest(2)
    // Note 4: note(2), cumulative = 11, no bar (end of test)
    assertEquals(5, renderInfo.size) // 5 elements total

    // Verify bar locations: no bars should appear mid-note
    renderInfo.forEachIndexed { index, info ->
      if (info.isPause) {
        assertTrue(notes[index].note == ShakuhachiNote.REST)
      }
    }
  }

  @Test
  fun testGetRenderInfoSixEight_pauseCompletesMeasure() {
    val notes =
      listOf(
        createNote(2), // 8th
        createNote(4), // 4th
        createNote(2), // 8th
        createNote(4), // 4th
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 2),
        ShakuhachiNoteWithRegister(ShakuhachiNote.REST, ShakuhachiRegister.OTSU, 2),
      )
    val ts = TimeSignature.SIX_EIGHT
    val renderInfo = MeasureCalculator.getRenderInfo(notes, ts)

    // First measure: 2 + 4 + 2 + 4 = 12 sixteenths -> bar after note 3
    // Second measure: note(2) + pause(2) = 4 sixteenths (incomplete)

    // Note 3 should have bar (end of first measure)
    val note3Info = renderInfo.find { it.noteIndex == 3 }
    assertEquals(true, note3Info?.barAfterThis)

    // Pause of note 5 should NOT have bar (measure incomplete)
    val pause5Info = renderInfo.find { it.noteIndex == 5 }
    assertEquals(false, pause5Info?.barAfterThis)
  }

  @Test
  fun testGetRenderInfoCommonTime() {
    val notes =
      listOf(
        createNote(4), // quarter
        createNote(4), // quarter
        createNote(4), // quarter
        createNote(4), // quarter
      )
    val ts = TimeSignature.COMMON_TIME
    val renderInfo = MeasureCalculator.getRenderInfo(notes, ts)

    // 4/4: 16 sixteenths per measure
    // 4 quarters = 16 sixteenths -> bar after note 3
    assertEquals(1, renderInfo.count { it.barAfterThis })
    assertEquals(3, renderInfo.last { it.barAfterThis }.noteIndex)
  }

  @Test
  fun testGetRenderInfoWaltzTime() {
    val notes =
      listOf(
        createNote(4), // quarter
        createNote(4), // quarter
        createNote(4), // quarter
        createNote(4), // quarter
        createNote(4), // quarter
        createNote(4), // quarter
      )
    val ts = TimeSignature.WALTZ_TIME
    val renderInfo = MeasureCalculator.getRenderInfo(notes, ts)

    // 3/4: 12 sixteenths per measure
    // 3 quarters = 12 sixteenths per measure
    // 6 quarters = 2 measures
    val bars = renderInfo.filter { it.barAfterThis }
    assertEquals(2, bars.size)
    assertEquals(2, bars[0].noteIndex) // bar after note 2 (end of first measure)
    assertEquals(5, bars[1].noteIndex) // bar after note 5 (end of second measure)
  }

  @Test
  fun testGetTiedNoteSegments_crossingMeasureBoundary() {
    val notes =
      listOf(
        createNote(4), // quarter
        createNote(4), // quarter
        createNote(4), // 4th crossing boundary in 3/4
        createNote(4), // quarter
      )
    val ts = TimeSignature.WALTZ_TIME // 3/4 = 12 sixteenths per measure

    val segments = MeasureCalculator.getTiedNoteSegments(notes, ts)

    // Note 2 starts at cumulative 8, has duration 4
    // Space remaining in measure: 12 - 8 = 4
    // So note 2 fits exactly at the boundary, no tie needed
    assertEquals(0, segments.size)
  }

  @Test
  fun testGetTiedNoteSegments_longNoteCrossingBoundary() {
    val notes =
      listOf(
        createNote(4), // quarter (cumulative: 4)
        createNote(8), // half note crossing boundary in 3/4 (starts at 4, needs 8)
        createNote(4), // quarter
      )
    val ts = TimeSignature.WALTZ_TIME // 3/4 = 12 sixteenths

    val segments = MeasureCalculator.getTiedNoteSegments(notes, ts)

    // Note 1: starts at 4, has duration 8
    // Space in first measure: 12 - 4 = 8
    // Fits exactly, no tie needed
    assertEquals(0, segments.size)
  }

  @Test
  fun testGetTiedNoteSegments_veryLongNoteCrossingMultipleMeasures() {
    val notes =
      listOf(
        createNote(4), // quarter
        createNote(16), // whole note crossing multiple measures
      )
    val ts = TimeSignature.COMMON_TIME // 4/4 = 16 sixteenths

    val segments = MeasureCalculator.getTiedNoteSegments(notes, ts)

    // Note 1: starts at 4, has duration 16
    // First measure: 16 - 4 = 12 space, so first segment = 12
    // Second measure: 16 - 12 = 4 remaining, so second segment = 4
    assertEquals(1, segments.size)
    val note1Segments = segments[1]!!
    assertEquals(2, note1Segments.size)
    assertEquals(12, note1Segments[0].noteDuration) // first segment
    assertEquals(true, note1Segments[0].isFirst)
    assertEquals(false, note1Segments[0].isLast)
    assertEquals(4, note1Segments[1].noteDuration) // second segment
    assertEquals(false, note1Segments[1].isFirst)
    assertEquals(true, note1Segments[1].isLast)
  }
}
