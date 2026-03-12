package com.shaku.hero.data

/**
 * Result of pitch detection matching against Shakuhachi pitches
 */
data class PitchDetectionResult(
  val pitch: ShakuhachiPitch,
  val proximity: Float,
)
