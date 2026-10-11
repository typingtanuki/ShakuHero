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
  ) = ShakuhachiNoteWithRegister(
    note = pitch,
    register = ShakuhachiRegister.OTSU,
    noteDuration = duration,
  )
}
