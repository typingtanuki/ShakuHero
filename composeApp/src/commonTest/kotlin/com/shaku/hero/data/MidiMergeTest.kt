package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertEquals

class MidiMergeTest {
    @Test
    fun testRepeatedNotesNotMerged() {
        // 120 BPM -> 500ms per beat -> 125ms per 16th note
        // msPer16th / 4 = 31.25ms
        val tempoBPM = 120.0f
        val msPer16th = 125L

        val notes =
            listOf(
                MidiNote(midiNumber = 50, startTimeMs = 0, durationMs = 100),
                // Gap of 20ms, which is < 31.25ms
                MidiNote(midiNumber = 50, startTimeMs = 120, durationMs = 100),
                // Enough notes to pass the "less than 10 notes" check
                MidiNote(midiNumber = 52, startTimeMs = 240, durationMs = 100),
                MidiNote(midiNumber = 54, startTimeMs = 360, durationMs = 100),
                MidiNote(midiNumber = 55, startTimeMs = 480, durationMs = 100),
                MidiNote(midiNumber = 57, startTimeMs = 600, durationMs = 100),
                MidiNote(midiNumber = 59, startTimeMs = 720, durationMs = 100),
                MidiNote(midiNumber = 60, startTimeMs = 840, durationMs = 100),
                MidiNote(midiNumber = 62, startTimeMs = 960, durationMs = 100),
                MidiNote(midiNumber = 64, startTimeMs = 1080, durationMs = 100),
            )

        val (error, shakuNotes) = MidiShakuConverter.convertMidiToShakuhachiNotes(notes, "Test", tempoBPM)

        assertEquals(null, error)
        // If they are merged, there will be 9 notes. If not, 10.
        assertEquals(10, shakuNotes.size, "Notes should not be merged if they have a positive gap")
    }

    @Test
    fun testOverlappingNotesMerged() {
        val tempoBPM = 120.0f

        val notes =
            listOf(
                MidiNote(midiNumber = 50, startTimeMs = 0, durationMs = 150),
                // Overlaps by 30ms (next starts at 120, previous ends at 150)
                MidiNote(midiNumber = 50, startTimeMs = 120, durationMs = 100),
                MidiNote(midiNumber = 52, startTimeMs = 240, durationMs = 100),
                MidiNote(midiNumber = 54, startTimeMs = 360, durationMs = 100),
                MidiNote(midiNumber = 55, startTimeMs = 480, durationMs = 100),
                MidiNote(midiNumber = 57, startTimeMs = 600, durationMs = 100),
                MidiNote(midiNumber = 59, startTimeMs = 720, durationMs = 100),
                MidiNote(midiNumber = 60, startTimeMs = 840, durationMs = 100),
                MidiNote(midiNumber = 62, startTimeMs = 960, durationMs = 100),
                MidiNote(midiNumber = 64, startTimeMs = 1080, durationMs = 100),
            )

        val (error, shakuNotes) = MidiShakuConverter.convertMidiToShakuhachiNotes(notes, "Test", tempoBPM)

        assertEquals(null, error)
        // They should be merged because they overlap
        assertEquals(9, shakuNotes.size, "Overlapping notes of same pitch should be merged")
    }
}
