package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Load the hato song and parse it
 */
class ParseHatoTest {
    @Test
    fun loadRawMidi() {
        val midiData = MidiParser.parseMidiFile("Hato.mid")
        assertEquals(null, midiData.songName)
        assertEquals(5, midiData.tracks.size)
        val track1 = midiData.tracks[0]
        val track2 = midiData.tracks[1]
        val track3 = midiData.tracks[2]
        val track4 = midiData.tracks[3]
        val track5 = midiData.tracks[4]

        assertEquals("Track 1 - Channel 0", track1.name)
        assertEquals("Orchestral Strings", track1.instrumentName)
        assertEquals(32, track1.notes.size)
        assertEquals("Track 1 - Channel 1", track2.name)
        assertEquals("Electric Bass(finger)", track2.instrumentName)
        assertEquals(38, track2.notes.size)
        assertEquals("Track 1 - Channel 2", track3.name)
        assertEquals("Steel String Guitar", track3.instrumentName)
        assertEquals(315, track3.notes.size)
        assertEquals("Track 1 - Channel 5", track4.name)
        assertEquals("String Ensemble 1", track4.instrumentName)
        assertEquals(7, track4.notes.size)
        assertEquals("Track 1 - Channel 9", track5.name)
        assertEquals("Electric Piano 1", track5.instrumentName)
        assertEquals(110, track5.notes.size)

        println(track1.notes)
    }

    @Test
    fun convertShaku() {
        val songs = MidiShakuConverter.processFile("Hato")
        assertEquals(1, songs.size)

        val song1 = songs[0]

        assertEquals("Hato - Orchestral Strings", song1.title)
        assertEquals(32, song1.notes.size)

        println(song1.notes)
    }
}
