package com.shaku.hero.data.notation

import com.shaku.hero.data.ShakuhachiNote
import kotlin.test.Test
import kotlin.test.assertEquals

class ShakuhachiNotationTest {
  private val notation = ShakuhachiNotation(NotationPreset.Kinko.toSettings())

  @Test
  fun kinkoMeasuredRestAndPhraseEndAreDistinct() {
    val rest = notation.getNoteDurationMarkup(ShakuhachiNote.REST, 4, 0)
    assertEquals(listOf(DotMark(DotSide.RIGHT, "▲")), rest.dots)
    assertEquals(true, rest.showPauseCircle)

    val phraseEnd = notation.getNoteDurationMarkup(ShakuhachiNote.PHRASE_END, 0, 4)
    assertEquals(emptyList(), phraseEnd.dots)
    assertEquals(false, phraseEnd.showPauseCircle)
    assertEquals("/", ShakuhachiNoteNotationConverter.getNoteGlyph(ShakuhachiNote.PHRASE_END, NoteGlyphSet.KINKO_KANA))
  }

  @Test
  fun kinkoDurationMarksFollowSixteenthUnitSlots() {
    val baseline = notation.getNoteDurationMarkup(ShakuhachiNote.RO, 4, 0)
    assertEquals(listOf(DotMark(DotSide.RIGHT, "•")), baseline.dots)
    assertEquals(0, baseline.lineCount)

    val halfBeat = notation.getNoteDurationMarkup(ShakuhachiNote.RO, 2, 0)
    assertEquals(listOf(DotMark(DotSide.RIGHT, "•")), halfBeat.dots)
    assertEquals(1, halfBeat.lineCount)

    val sixteenth = notation.getNoteDurationMarkup(ShakuhachiNote.RO, 1, 0)
    assertEquals(2, sixteenth.lineCount)

    val offsetHalfBeat = notation.getNoteDurationMarkup(ShakuhachiNote.RO, 2, 2)
    assertEquals(listOf(DotMark(DotSide.LEFT, "•")), offsetHalfBeat.dots)
  }
}
