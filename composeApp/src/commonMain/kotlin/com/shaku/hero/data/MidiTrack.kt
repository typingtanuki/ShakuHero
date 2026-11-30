package com.shaku.hero.data

internal const val GENERAL_MIDI_PERCUSSION_CHANNEL = 9

/**
 * Data class representing a MIDI track.
 *
 * @property name The name of the track (from MIDI track name meta event).
 * @property notes List of MIDI notes in this track.
 * @property instrumentName The instrument active at the channel's latest note onset, if known.
 * @property tempoBPM Tempo in beats per minute.
 * @property timeSignature The time signature for this track (default: 4/4).
 * @property channel Zero-based source channel; 9 is the General MIDI percussion channel.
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
