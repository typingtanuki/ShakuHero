package com.shaku.hero.viewmodel

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChallengeScoreTest {
  @Test
  fun averagesCompletedNoteAccuracy() {
    assertEquals(50, averageAccuracyPercent(listOf(0f, 0.5f, 1f)))
  }

  @Test
  fun hasNoScoreBeforeAnyNotesAreCompleted() {
    assertNull(averageAccuracyPercent(emptyList()))
  }
}
