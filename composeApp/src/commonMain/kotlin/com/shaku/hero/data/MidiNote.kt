package com.shaku.hero.data

/**
 * Data class representing a MIDI note
 */
data class MidiNote(
    val midiNumber: Int, // MIDI note number (0-127)
    val duration: Float, // Duration in beats
)
