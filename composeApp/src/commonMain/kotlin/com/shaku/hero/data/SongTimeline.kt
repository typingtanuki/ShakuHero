package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

/**
 * Represents a timeline of notes with their scheduled playback times.
 * This allows for generating the entire song sequence upfront and playing it back
 * without blocking delays in the main coroutine.
 */
data class SongTimeline(
    val notes: List<ShakuhachiNoteWithRegister>,
    val events: List<TimelineEvent>,
) {
    /**
     * Total duration of the song in milliseconds
     */
    val totalDuration: Long
        get() = events.maxOfOrNull { it.time + it.duration } ?: 0L
}

/**
 * A single event in the timeline (either a note playback or a pause)
 */
data class TimelineEvent(
    val time: Long, // Start time in milliseconds from beginning of song
    val duration: Long, // Duration of this event in milliseconds
    val noteIndex: Int?, // Index of the note being played, or null for pauses
    val frequency: Float?, // Frequency to play (for notes), null for pauses
) {
    /**
     * End time of this event
     */
    val endTime: Long
        get() = time + duration
}

/**
 * Utility function to create a timeline from a list of notes
 */
fun createSongTimeline(notes: List<ShakuhachiNoteWithRegister>): SongTimeline {
    val events = mutableListOf<TimelineEvent>()
    var currentTime = 0L

    for ((index, note) in notes.withIndex()) {
        // Add note event
        if (note.noteDuration > 0) {
            events.add(
                TimelineEvent(
                    time = currentTime,
                    duration = note.noteDuration.toLong(),
                    noteIndex = index,
                    frequency = null, // Frequency will be resolved later based on pitch
                ),
            )
        }

        // Update current time to end of this note
        currentTime += note.noteDuration

        // Add pause event if there's a pause after this note
        if (note.pauseDuration > 0) {
            events.add(
                TimelineEvent(
                    time = currentTime,
                    duration = note.pauseDuration.toLong(),
                    noteIndex = null, // This is a pause, not a note
                    frequency = null,
                ),
            )
            currentTime += note.pauseDuration
        }
    }

    return SongTimeline(notes = notes, events = events)
}
