package com.shaku.hero.viewmodel

import kotlin.math.roundToInt

internal fun averageAccuracyPercent(scores: Collection<Float>): Int? =
  if (scores.isEmpty()) {
    null
  } else {
    (scores.average() * 100).roundToInt()
  }
