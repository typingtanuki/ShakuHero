package com.shaku.hero.data

/**
 * Data class representing a MIDI track.
 *
 * @property name The name of the track (from MIDI track name meta event).
 * @property notes List of MIDI notes in this track.
 * @property instrumentName The instrument name if specified in the MIDI file.
 * @property tempoBPM Tempo in beats per minute.
 * @property timeSignature The time signature for this track (default: 4/4).
 */
data class MidiTrack(
  val name: String,
  val notes: List<MidiNote>,
  val instrumentName: String? = null,
  val tempoBPM: Float = 120.0f,
  val timeSignature: TimeSignature = TimeSignature.COMMON_TIME,
  val tempoChanges: List<TempoChange> = emptyList(),
  val timeSignatureChanges: List<MidiMeterChange> = emptyList(),
  val ticksPerQuarterNote: Int = 480,
  val sourceTrackIndex: Int? = null,
  val channel: Int? = null,
)
