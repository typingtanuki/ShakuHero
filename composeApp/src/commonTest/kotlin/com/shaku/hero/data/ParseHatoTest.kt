package com.shaku.hero.data

import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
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
        val track1 = midiData.tracks[0];
        val track2 = midiData.tracks[1];
        val track3 = midiData.tracks[2];
        val track4 = midiData.tracks[3];
        val track5 = midiData.tracks[4];

        assertEquals("Track 1 - Channel 0", track1.name);
        assertEquals("Orchestral Strings", track1.instrumentName);
        assertEquals(29, track1.notes.size);
        assertEquals("Track 1 - Channel 1", track2.name);
        assertEquals("Electric Bass(finger)", track2.instrumentName);
        assertEquals(35, track2.notes.size);
        assertEquals("Track 1 - Channel 2", track3.name);
        assertEquals("Steel String Guitar", track3.instrumentName);
        assertEquals(302, track3.notes.size);
        assertEquals("Track 1 - Channel 5", track4.name);
        assertEquals("String Ensemble 1", track4.instrumentName);
        assertEquals(7, track4.notes.size);
        assertEquals("Track 1 - Channel 9", track5.name);
        assertEquals("Electric Piano 1", track5.instrumentName);
        assertEquals(109, track5.notes.size);
    }

    @Test
    fun convertShaku() {
        val songs = MidiShakuConverter.processFile("Hato")
        assertEquals(5, songs.size)

        val song1 = songs[0];
        val song2 = songs[1];
        val song3 = songs[2];
        val song4 = songs[3];
        val song5 = songs[4];

        assertEquals("Hato - Orchestral Strings", song1.title);
        assertEquals(29, song1.notes.size);
        assertEquals("Hato - Electric Bass(finger)", song2.title);
        assertEquals(35, song2.notes.size);
        assertEquals("Hato - Steel String Guitar", song3.title);
        assertEquals(302, song3.notes.size);
        assertEquals("Hato - String Ensemble 1", song4.title);
        assertEquals(7, song4.notes.size);
        assertEquals("Hato - Electric Piano 1", song5.title);
        assertEquals(109, song5.notes.size);

        println(song1.notes)

    }
}
