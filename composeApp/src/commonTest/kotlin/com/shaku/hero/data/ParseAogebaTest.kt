package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Load the Aogeba song and parse it
 */
class ParseAogebaTest {
    @Test
    fun loadRawMidi() {
        val midiData = MidiParser.parseMidiFile("Aogeba.mid")
        assertEquals(null, midiData.songName)
        assertEquals(2, midiData.tracks.size)
    }

    @Test
    fun convertShaku() {
        val songs = MidiShakuConverter.processFile("Aogeba")
        assertEquals(1, songs.size)

        val song1 = songs[0]
        assertEquals("Aogeba", song1.title)

        // Print notes to update test expectations
        println("ACTUAL NOTES for Aogeba:")
        song1.notes.forEach {
            println(
                "ShakuhachiNoteWithRegister(ShakuhachiNote.${it.note.name}, ShakuhachiRegister.${it.register.name}, ${it.noteDuration}, ${it.pauseDuration}),",
            )
        }

        assertEquals(56, song1.notes.size)

        val miniSong = listOf(song1.notes[0]) + song1.notes.takeLast(5)

        val expected =
            listOf(
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 4, 2),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RI_DM, ShakuhachiRegister.OTSU, 4, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 4, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 8, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 4, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 12, 0),
            )

        assertEquals(expected.size, miniSong.size)
        for (i in expected.indices) {
            assertEquals(expected[i].note, miniSong[i].note, "Note at index $i does not match")
            assertEquals(expected[i].register, miniSong[i].register, "Register at index $i does not match")
        }
    }
}
