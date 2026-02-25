package com.shaku.hero.data

/**
 * Data class representing a MIDI note with timing information
 * All times are in milliseconds (ms)
 */
data class MidiNote(
    val midiNumber: Int, // MIDI note number (0-127)
    val startTimeMs: Long, // Start time in milliseconds (absolute position)
    val durationMs: Int, // Duration in milliseconds (rounded to nearest ms)
    val velocity: Float = 1.0f, // Velocity (volume) of the note
)
