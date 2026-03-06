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
        val track1 = midiData.tracks[0]
        val track2 = midiData.tracks[1]

        assertEquals("Track 1 - Channel 0", track1.name)
        assertEquals(null, track1.instrumentName)
        assertEquals(59, track1.notes.size)
        assertEquals("Track 1 - Channel 1", track2.name)
        assertEquals(null, track2.instrumentName)
        assertEquals(80, track2.notes.size)
    }

    @Test
    fun convertShaku() {
        val songs = MidiShakuConverter.processFile("Aogeba")
        assertEquals(1, songs.size)

        val song1 = songs[0]

        // When there's only one valid track, use just the song name
        assertEquals("Aogeba", song1.title)
        assertEquals(59, song1.notes.size)

        val miniSong = listOf(song1.notes[0]) + song1.notes.takeLast(5)

        var best =
            listOf(
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 0, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RI_DM, ShakuhachiRegister.OTSU, 0, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 0, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 0, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 0, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 0, 0),
            )

        assertEquals(best.size, miniSong.size)
        for (i in best.indices) {
            assertEquals(best[i].note, miniSong[i].note, "Note at index $i does not match")
            assertEquals(best[i].register, miniSong[i].register, "Register at index $i does not match")
        }
    }
}
