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

        val expected =
            listOf(
                ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 4, 6),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 4, 6),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 8, 1),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 4, 6),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 8, 6),
                ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 4, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 4, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 4, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 8, 1),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 6, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2, 6),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.KAN, 6, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 2, 6),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 4, 6),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 2, 6),
                ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 8, 0),
            )

        assertEquals(expected.size, song1.notes.size, "Note count mismatch")
        for (i in expected.indices) {
            assertEquals(expected[i].note, song1.notes[i].note, "Note at index $i does not match")
            assertEquals(expected[i].register, song1.notes[i].register, "Register at index $i does not match")
            assertEquals(expected[i].noteDuration, song1.notes[i].noteDuration, "Duration at index $i does not match")
            assertEquals(expected[i].pauseDuration, song1.notes[i].pauseDuration, "Pause at index $i does not match")
        }
    }
}
