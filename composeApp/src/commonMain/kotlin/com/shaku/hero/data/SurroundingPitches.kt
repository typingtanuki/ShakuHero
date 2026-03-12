package com.shaku.hero.data

/**
 * Result of finding surrounding pitches for a frequency
 */
data class SurroundingPitches(
  val upper: ShakuhachiPitch?,
  val current: ShakuhachiPitch?,
  val lower: ShakuhachiPitch?,
)
