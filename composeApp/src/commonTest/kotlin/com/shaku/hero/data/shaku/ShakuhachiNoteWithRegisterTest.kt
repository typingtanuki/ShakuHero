package com.shaku.hero.data.shaku

import com.shaku.hero.data.NoteExpressionPoint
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
  fun expressionCurveProvidesInterpolatedVolumeForNotationRendering() {
    val note =
      ShakuhachiNoteWithRegister(
        ShakuhachiNote.RO,
        ShakuhachiRegister.OTSU,
        8,
        expression = 0.25f,
        expressionCurve =
          listOf(
            NoteExpressionPoint(0.0, expression = 0.25f),
            NoteExpressionPoint(8.0, expression = 0.75f),
          ),
      )

    assertEquals(0.25f, note.expressionAt(0.0))
    assertEquals(0.5f, note.expressionAt(4.0))
    assertEquals(0.75f, note.expressionAt(8.0))
    assertEquals(true, note.hasExpressionChanges())
  }

  @Test
  fun doesNotRestoreMeasuredDurationsAfterNotationChanges() {
    val source = listOf(ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 1, measuredDurationMs = 125L))
    val edited = listOf(source.single().copy(noteDuration = 2, measuredDurationMs = null))

    assertNull(restoreMeasuredDurationsIfUnchanged(source, edited).single().measuredDurationMs)
  }
}
