package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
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
        assertEquals(32, track1.notes.size)
    }

    @Test
    fun convertShaku() {
        val songs = MidiShakuConverter.processFile("Hato")
        val song1 = songs.find { it.title == "Hato - Orchestral Strings" }!!

        assertEquals(32, song1.notes.size, "Note count mismatch")

        // Verifying first 5 notes
        val firstFive = song1.notes.take(5)
        val expectedFirstFive =
            listOf(
                ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 4, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 4, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 8, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2, 0),
            )

        for (i in expectedFirstFive.indices) {
            assertEquals(expectedFirstFive[i].note, firstFive[i].note, "Note at index $i mismatch")
            assertEquals(expectedFirstFive[i].register, firstFive[i].register, "Register at index $i mismatch")
        }
    }
}
