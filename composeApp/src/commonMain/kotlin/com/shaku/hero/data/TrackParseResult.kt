package com.shaku.hero.data

/**
 * Result of parsing a single MIDI track
 */
data class TrackParseResult(
  val notesByChannel: Map<Int, List<MidiNote>>,
  val trackName: String,
  val instrumentNames: Map<Int, String?>,
  val songName: String?,
  val tempoBPM: Float?,
)
