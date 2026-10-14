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
