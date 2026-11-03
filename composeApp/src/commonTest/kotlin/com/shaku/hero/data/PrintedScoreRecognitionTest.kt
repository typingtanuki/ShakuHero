package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PrintedScoreRecognitionTest {
  @Test
  fun readsVerticalColumnsRightToLeftAndFlagsLowConfidence() {
    val draft =
      PrintedScoreNotationParser.parseKinkoVertical(
        listOf(
          RecognizedScoreText("ツ", 0.62f, left = 20, top = 10, width = 24, height = 24),
          RecognizedScoreText("ロ", 0.92f, left = 100, top = 10, width = 24, height = 24),
        ),
      )

    assertEquals("ロツ", draft.notationText)
    assertEquals(listOf(ShakuhachiNote.RO, ShakuhachiNote.TSU), draft.candidates.map { it.note.note })
    assertEquals(listOf(0.92f, 0.62f), draft.candidates.map { it.confidence })
    assertTrue(draft.requiresReview)
  }

  @Test
  fun keepsUnrecognizedTextForManualReview() {
    val draft =
      PrintedScoreNotationParser.parseKinkoVertical(
        listOf(RecognizedScoreText("漢", 0.9f, left = 20, top = 10, width = 24, height = 24)),
      )

    assertTrue(draft.candidates.isEmpty())
    assertEquals(listOf("漢"), draft.unrecognizedText)
    assertTrue(draft.requiresReview)
  }

  @Test
  fun recoversKinkoNotesAfterUnrecognizedTitleText() {
    val draft =
      PrintedScoreNotationParser.parseKinkoVertical(
        listOf(
          RecognizedScoreText("漢", 0.9f, left = 200, top = 10, width = 24, height = 24),
          RecognizedScoreText("ロ", 0.9f, left = 100, top = 10, width = 24, height = 24),
          RecognizedScoreText("ツ", 0.9f, left = 100, top = 40, width = 24, height = 24),
        ),
      )

    assertEquals("漢ロツ", draft.notationText)
    assertEquals(listOf(ShakuhachiNote.RO, ShakuhachiNote.TSU), draft.candidates.map { it.note.note })
    assertEquals(listOf("漢"), draft.unrecognizedText)
  }
}
