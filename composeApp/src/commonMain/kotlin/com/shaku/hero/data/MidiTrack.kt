package com.shaku.hero.data

/**
 * Data class representing a MIDI track
 */
data class MidiTrack(
    val name: String,
    val notes: List<MidiNote>,
    val instrumentName: String? = null,
    val tempoBPM: Float = 120.0f, // Beats per minute for this track
)
