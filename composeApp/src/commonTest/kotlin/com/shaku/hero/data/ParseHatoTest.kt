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
    }

    @Test
    fun convertShaku() {
        val songs = MidiShakuConverter.processFile("Hato")
        assertEquals(1, songs.size)

        val song1 = songs[0]

        // When there's only one valid track, use just the song name
        assertEquals("Hato", song1.title)
        assertEquals(32, song1.notes.size)

        val best =
            listOf(
                ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 4, 4),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 4, 4),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 8, 1),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 4, 4),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 8, 8),
                ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 4, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 8, 1),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2, 4),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.KAN, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.KAN, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.KAN, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 2, 4),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2, 4),
                ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2, 0),
                ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 2, 4),
                ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 8, 0),
            )

        for (i in best.indices) {
            println(i)
            print("> ")
            println(song1.notes[i])
            print("  ")
            println(best[i])
        }

        assertEquals(best.size, song1.notes.size)
        for (i in best.indices) {
            println(i)
            assertEquals(best[i].note, song1.notes[i].note, "Note at index $i does not match")
            assertEquals(best[i].register, song1.notes[i].register, "Register at index $i does not match")
            assertEquals(best[i].noteDuration, song1.notes[i].noteDuration, "Duration at index $i does not match")
            assertEquals(best[i].pauseDuration, song1.notes[i].pauseDuration, "Pause at index $i does not match")
        }
    }
}
