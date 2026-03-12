package com.shaku.hero.data

/**
 * Result of parsing a western note name
 */
data class ParsedNoteName(
  val note: String,
  val octave: Int,
)
