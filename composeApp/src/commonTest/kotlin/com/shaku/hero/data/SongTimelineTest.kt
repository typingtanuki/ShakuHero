package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals

class SongTimelineTest {
    @Test
    fun testCreateSongTimeline() {
        // Create a simple sequence of notes with different durations
        val notes =
            listOf(
                ShakuhachiNoteWithRegister(
                    note = ShakuhachiNote.RO,
                    register = ShakuhachiRegister.OTSU,
                    // 1 second
                    noteDuration = 1000,
                    // 0.5 second pause
                    pauseDuration = 500,
                ),
                ShakuhachiNoteWithRegister(
                    note = ShakuhachiNote.TSU,
                    register = ShakuhachiRegister.OTSU,
                    // 1.5 seconds
                    noteDuration = 1500,
                    // 0.25 second pause
                    pauseDuration = 250,
                ),
                ShakuhachiNoteWithRegister(
                    note = ShakuhachiNote.RE,
                    register = ShakuhachiRegister.OTSU,
                    // 0.8 seconds
                    noteDuration = 800,
                    // No pause after last note
                    pauseDuration = 0,
                ),
            )

        val timeline = createSongTimeline(notes)

        // Verify the timeline has the correct number of events
        assertEquals(5, timeline.events.size) // 3 notes + 2 pauses

        // Verify first event (first note)
        val firstEvent = timeline.events[0]
        assertEquals(0L, firstEvent.time)
        assertEquals(1000L, firstEvent.duration)
        assertEquals(0, firstEvent.noteIndex)
        assertEquals(null, firstEvent.frequency)

        // Verify second event (first pause)
        val secondEvent = timeline.events[1]
        assertEquals(1000L, secondEvent.time) // Starts after first note ends
        assertEquals(500L, secondEvent.duration)
        assertEquals(null, secondEvent.noteIndex) // Pause has no note index
        assertEquals(null, secondEvent.frequency)

        // Verify third event (second note)
        val thirdEvent = timeline.events[2]
        assertEquals(1500L, thirdEvent.time) // Starts after first note + first pause
        assertEquals(1500L, thirdEvent.duration)
        assertEquals(1, thirdEvent.noteIndex)
        assertEquals(null, thirdEvent.frequency)

        // Verify total duration
        assertEquals(4050L, timeline.totalDuration) // 1000 + 500 + 1500 + 250 + 800
    }

    @Test
    fun testCreateSongTimelineWithNoPauses() {
        // Create notes with no pauses
        val notes =
            listOf(
                ShakuhachiNoteWithRegister(
                    note = ShakuhachiNote.RO,
                    register = ShakuhachiRegister.OTSU,
                    noteDuration = 1000,
                    pauseDuration = 0,
                ),
                ShakuhachiNoteWithRegister(
                    note = ShakuhachiNote.TSU,
                    register = ShakuhachiRegister.OTSU,
                    noteDuration = 500,
                    pauseDuration = 0,
                ),
            )

        val timeline = createSongTimeline(notes)

        // Should have only 2 events (no pauses)
        assertEquals(2, timeline.events.size)

        // Verify timing
        val firstEvent = timeline.events[0]
        val secondEvent = timeline.events[1]

        assertEquals(0L, firstEvent.time)
        assertEquals(1000L, firstEvent.duration)
        assertEquals(0, firstEvent.noteIndex)

        assertEquals(1000L, secondEvent.time) // Starts after first note
        assertEquals(500L, secondEvent.duration)
        assertEquals(1, secondEvent.noteIndex)
    }
}
