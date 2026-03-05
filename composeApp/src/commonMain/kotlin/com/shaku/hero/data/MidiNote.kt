package com.shaku.hero.data

/**
 * Data class representing a MIDI note with timing information
 * All times are in milliseconds (ms)
 */
data class MidiNote(
    val midiNumber: Int,
    val startTimeMs: Long,
    val durationMs: Int,
    val velocity: Float = 1.0f,
)
