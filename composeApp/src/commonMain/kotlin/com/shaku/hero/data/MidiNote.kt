package com.shaku.hero.data

/**
 * Data class representing a MIDI note with timing information
 */
data class MidiNote(
    val midiNumber: Int, // MIDI note number (0-127)
    val startTime: Long, // Start time in ticks (absolute position)
    val duration: Float, // Duration in beats
    val velocity: Float = 1.0f, // Velocity (volume) of the note
)
