package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GuidedExerciseCatalogTest {
  @Test
  fun providesUsableExercisesWithInstructions() {
    val exercises = GuidedExerciseCatalog.exercises

    assertTrue(exercises.isNotEmpty())
    assertEquals(exercises.size, exercises.map { it.id }.toSet().size)
    assertFalse(exercises.any { it.notes.isEmpty() || it.practiceTip.isNullOrBlank() })
  }
}
