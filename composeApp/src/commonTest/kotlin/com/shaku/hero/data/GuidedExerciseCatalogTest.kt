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

  @Test
  fun providesDedicatedMeriAndDaiMeriPitchFinderDrills() {
    val meri = GuidedExerciseCatalog.exercises.single { it.id == "guided-meri-pitch-finder" }
    val daiMeri = GuidedExerciseCatalog.exercises.single { it.id == "guided-dai-meri-pitch-finder" }

    assertTrue(meri.notes.any { it.note.isMeri() && !it.note.isDaiMeri() })
    assertTrue(daiMeri.notes.any { it.note.isDaiMeri() })
    assertTrue(meri.notes.any { !it.note.isMeri() })
    assertTrue(daiMeri.notes.any { !it.note.isMeri() })
  }
}
