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
    // Aogeba.mid metadata name check
    assertEquals("Aogeba", midiData.songName)
    assertEquals(2, midiData.tracks.size)
  }

  @Test
  fun convertShaku() {
    val songs = MidiShakuConverter.processFile("Aogeba.mid")
    assertEquals(2, songs.size)

    val song1 = songs[0]
    // The title should follow new rules: <song name> - <track name>
    assertEquals("Aogeba", song1.title)

    assertEquals(60, song1.notes.size)

    val miniSong = listOf(song1.notes[0]) + song1.notes.takeLast(5)

    val expected =
      listOf(
        ShakuhachiNoteWithRegister(ShakuhachiNote.RI_M, ShakuhachiRegister.OTSU, 4, 0),
        ShakuhachiNoteWithRegister(ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 2, 0),
        ShakuhachiNoteWithRegister(ShakuhachiNote.RI_M, ShakuhachiRegister.OTSU, 4, 0),
        ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 2, 0),
        ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 6, 1),
        ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 4, 0),
      )

    assertEquals(expected.size, miniSong.size)
    for (i in expected.indices) {
      assertEquals(expected[i].note, miniSong[i].note, "Note at index $i does not match")
      assertEquals(
        expected[i].register,
        miniSong[i].register,
        "Register at index $i does not match",
      )
    }
  }
}
