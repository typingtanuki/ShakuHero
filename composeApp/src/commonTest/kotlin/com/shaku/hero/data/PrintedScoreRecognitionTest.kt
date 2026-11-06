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

  @Test
  fun normalizesUserConfirmedKinkoOcrAliases() {
    val draft =
      PrintedScoreNotationParser.parseKinkoVertical(
        listOf(
          RecognizedScoreText("ヘ", 0.9f, left = 100, top = 10, width = 24, height = 24),
          RecognizedScoreText("へ", 0.9f, left = 100, top = 25, width = 24, height = 24),
          RecognizedScoreText("ウ", 0.9f, left = 100, top = 40, width = 24, height = 24),
          RecognizedScoreText("ゥ", 0.9f, left = 100, top = 55, width = 24, height = 24),
          RecognizedScoreText("ハ", 0.9f, left = 100, top = 70, width = 24, height = 24),
          RecognizedScoreText("ラ", 0.9f, left = 100, top = 100, width = 24, height = 24),
          RecognizedScoreText("エ", 0.9f, left = 100, top = 130, width = 24, height = 24),
          RecognizedScoreText("五", 0.9f, left = 100, top = 160, width = 24, height = 24),
        ),
      )

    assertEquals("ヘへウゥハラエ五", draft.notationText)
    assertEquals(
      listOf(
        ShakuhachiNote.CHI_M,
        ShakuhachiNote.CHI_M,
        ShakuhachiNote.TSU_DM,
        ShakuhachiNote.TSU_DM,
        ShakuhachiNote.RE_M,
        ShakuhachiNote.HI_M,
        ShakuhachiNote.RE_M,
        ShakuhachiNote.RO,
      ),
      draft.candidates.map { it.note.note },
    )
    assertTrue(draft.unrecognizedText.isEmpty())
  }
}
