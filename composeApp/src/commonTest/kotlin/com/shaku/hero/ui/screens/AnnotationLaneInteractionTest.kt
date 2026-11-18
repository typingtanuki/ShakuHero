package com.shaku.hero.ui.screens

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AnnotationLaneInteractionTest {
  @Test
  fun onlyUpperHalfOfChartTargetsGeneratedAnnotations() {
    assertTrue(annotationTapTargetsGeneratedLane(0f, 160f))
    assertTrue(annotationTapTargetsGeneratedLane(79.9f, 160f))
    assertFalse(annotationTapTargetsGeneratedLane(80f, 160f))
    assertFalse(annotationTapTargetsGeneratedLane(159f, 160f))
    assertFalse(annotationTapTargetsGeneratedLane(-1f, 160f))
    assertFalse(annotationTapTargetsGeneratedLane(0f, 0f))
  }
}
