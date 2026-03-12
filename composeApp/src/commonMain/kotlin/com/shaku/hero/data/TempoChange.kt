package com.shaku.hero.data

/**
 * Represents a MIDI tempo change
 */
data class TempoChange(
  val tick: Long,
  val microsecondsPerQuarter: Int,
)
