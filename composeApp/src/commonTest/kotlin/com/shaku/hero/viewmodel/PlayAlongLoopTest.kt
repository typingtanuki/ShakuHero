package com.shaku.hero.viewmodel

import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlayAlongLoopTest {
  @Test
  fun progressionWrapsAtLoopEndAndSkipsPhraseMarkersInsideTheRange() {
    val notes =
      listOf(
        ShakuhachiNote.RO,
        ShakuhachiNote.TSU,
        ShakuhachiNote.PHRASE_END,
        ShakuhachiNote.RE,
        ShakuhachiNote.HI,
      ).map { ShakuhachiNoteWithRegister(it, ShakuhachiRegister.OTSU, noteDuration = if (it == ShakuhachiNote.PHRASE_END) 0 else 1) }

    assertEquals(3, nextPlayAlongNoteIndex(1, notes, 1, 3))
    assertEquals(1, nextPlayAlongNoteIndex(3, notes, 1, 3))
    assertNull(nextPlayAlongNoteIndex(4, notes, null, null))
  }
}
