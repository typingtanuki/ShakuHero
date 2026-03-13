package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertEquals

class MidiDataTest {
  @Test
  fun testMidiDataNotes() {
    val note1 = MidiNote(60, 0, 500)
    val note2 = MidiNote(62, 500, 500)
    val track1 = MidiTrack("Track 1", listOf(note1), "Piano", 120f)
    val track2 = MidiTrack("Track 2", listOf(note2), "Flute", 120f)

    val midiData = MidiData(listOf(track1, track2), "Song")

    assertEquals(2, midiData.notes.size)
    assertEquals(listOf(note1, note2), midiData.notes)
  }
}
