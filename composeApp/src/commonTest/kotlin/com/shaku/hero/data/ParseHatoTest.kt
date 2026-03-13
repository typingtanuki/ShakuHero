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
    assertEquals("Hato", midiData.songName)
    assertEquals(5, midiData.tracks.size)

    val song1 = midiData.tracks.find { it.instrumentName == "Orchestral Strings" }!!

    assertEquals(32, song1.notes.size, "Note count mismatch")
  }

  @Test
  fun convertShaku() {
    val songs = MidiShakuConverter.processFile("Hato.mid")
    println(songs.map { it.title })
    val song1 = songs.find { it.title == "Hato - Orchestral Strings" }!!

    assertEquals(32, song1.notes.size, "Note count mismatch")

    // Verifying first 5 notes
    val notes = song1.notes
    val expected =
      listOf(
        ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 4, 0),
        ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 4, 0),
        ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 8, 1),
        ShakuhachiNoteWithRegister(ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 2, 0),
        ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2, 0),
        ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 4, 0),
        ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 8, 1),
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
        ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2, 0),
        ShakuhachiNoteWithRegister(ShakuhachiNote.HI, ShakuhachiRegister.OTSU, 2, 0),
        ShakuhachiNoteWithRegister(ShakuhachiNote.HI, ShakuhachiRegister.OTSU, 2, 0),
        ShakuhachiNoteWithRegister(ShakuhachiNote.HI, ShakuhachiRegister.OTSU, 2, 0),
        ShakuhachiNoteWithRegister(ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 2, 0),
        ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2, 0),
        ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2, 0),
        ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2, 0),
        ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 2, 0),
        ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 8, 0),
      )

    for (i in notes.indices) {
      assertEquals(expected[i].note, notes[i].note, "Note at index $i mismatch")
      assertEquals(expected[i].register, notes[i].register, "Register at index $i mismatch")
      assertEquals(expected[i].noteDuration, notes[i].noteDuration, "Duration at index $i mismatch")
      assertEquals(expected[i].pauseDuration, notes[i].pauseDuration, "Pause at index $i mismatch")
    }
  }
}
