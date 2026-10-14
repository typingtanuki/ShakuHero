package com.shaku.hero.data.shaku

import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ShakuhachiNoteWithRegisterTest {
  @Test
  fun restoresMeasuredDurationsWhenNotationIsUnchanged() {
    val source = listOf(ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 1, measuredDurationMs = 125L))
    val edited = source.map { it.copy(measuredDurationMs = null) }

    assertEquals(125L, restoreMeasuredDurationsIfUnchanged(source, edited).single().measuredDurationMs)
  }

  @Test
  fun doesNotRestoreMeasuredDurationsAfterNotationChanges() {
    val source = listOf(ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 1, measuredDurationMs = 125L))
    val edited = listOf(source.single().copy(noteDuration = 2, measuredDurationMs = null))

    assertNull(restoreMeasuredDurationsIfUnchanged(source, edited).single().measuredDurationMs)
  }
}
