package com.shaku.hero.data

/**
 * Result of parsing a single MIDI track
 */
data class TrackParseResult(
  val notesByChannel: Map<Int, List<MidiNote>>,
  val trackName: String,
  val instrumentNames: Map<Int, String?>,
  val tempoBPM: Float?,
  val timeSignature: TimeSignature = TimeSignature.COMMON_TIME,
  val tempoChanges: List<TempoChange> = emptyList(),
  val timeSignatureChanges: List<MidiMeterChange> = emptyList(),
  val unsupportedFeatures: List<String> = emptyList(),
)
