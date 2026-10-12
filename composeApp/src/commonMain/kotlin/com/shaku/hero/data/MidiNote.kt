package com.shaku.hero.data

/**
 * Data class representing a MIDI note with timing and expression information
 * All times are in milliseconds (ms)
 */
data class MidiNote(
  val midiNumber: Int,
  val startTimeMs: Long,
  val durationMs: Int,
  val velocity: Float = 1.0f,
  val releaseVelocity: Float = 0.5f,
  val pitchBend: Float = 0f, // in semitones
  val vibrato: Float = 0f, // 0 to 1
  val tremoloAmplitude: Float = 0f, // 0 to 1
  val decay: Float = 0f, // 0 to 1
  val expression: Float = 1.0f, // CC 11/7, 0 to 1
  val brightness: Float = 0.5f, // CC 74, 0 to 1
  val aftertouch: Float = 0f, // 0 to 1
  val portamento: Boolean = false,
  val startTimeInSixteenths: Double? = null,
  val durationInSixteenths: Double? = null,
  val expressionCurve: List<NoteExpressionPoint> = emptyList(),
)
