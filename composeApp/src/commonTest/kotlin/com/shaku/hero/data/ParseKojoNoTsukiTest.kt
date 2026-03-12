package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * Load the hato song and parse it
 */
class ParseKojoNoTsukiTest {
  @Test
  fun loadRawMidi() {
    val midiData = MidiParser.parseMidiFile("kojo_no_tsuki.mid")
    assertEquals("Kojo no Tsuki  (ancient castle)", midiData.songName)
    assertEquals(4, midiData.tracks.size)

    val instrumentNames = midiData.tracks.mapNotNull { it.instrumentName }
    assertEquals(listOf("Skakuhachi", "Koto", "Vibraphone", "Pan Flute"), instrumentNames)

    val song1 = midiData.tracks.find { it.instrumentName == "Skakuhachi" }
    assertNotNull(song1)
    assertEquals("Kojo no Tsuki melody", song1.name)
    assertEquals(41, song1.notes.size, "Note count mismatch, found ${song1.notes.size}")
  }

  @Test
  fun convertShaku() {
    val songs = MidiShakuConverter.processFile("kojo_no_tsuki")
    val song1 =
      songs.find { it.title == "Kojo No Tsuki (ancient Castle) - Skakuhachi - Kojo No Tsuki Melody" }

    assertNotNull(song1)
    assertEquals(41, song1.notes.size, "Note count mismatch, found ${song1.notes.size}")

    // Verifying first 5 notes
    val notes =
      song1.notes
        .take(4)
        .map { ShakuhachiNoteWithRegister(it.note, it.register, it.noteDuration, it.pauseDuration) }

    val expected =
      listOf(
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.KAN, 4, 0),
        ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.KAN, 4, 0),
        ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.KAN, 4, 0),
        ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.KAN, 4, 0),
      )

    println("notes")
    printNotes(notes)
    println("expected")
    printNotes(expected)

    for (i in notes.indices) {
      assertEquals(
        expected[i].note,
        notes[i].note,
        "Note at index $i mismatch: ${expected[i].note} ${notes[i].note}",
      )
      assertEquals(
        expected[i].register,
        notes[i].register,
        "Register at index $i mismatch: ${expected[i].register}, ${notes[i].register}",
      )
      assertEquals(
        expected[i].noteDuration,
        notes[i].noteDuration,
        "Duration at index $i mismatch: ${expected[i].noteDuration}, ${notes[i].noteDuration}",
      )
      assertEquals(
        expected[i].pauseDuration,
        notes[i].pauseDuration,
        "Pause at index $i mismatch: ${expected[i].pauseDuration}, ${notes[i].pauseDuration}",
      )
    }
  }
}

fun printNotes(notes: List<ShakuhachiNoteWithRegister>) {
  var prev: Int? = null
  for (note in notes) {
    var interval = 0
    if (prev != null) {
      interval = prev - note.note.intervalFromRo
    }
    println("$interval ${note.register} ${note.noteDuration} ${note.pauseDuration}")
    prev = note.note.intervalFromRo
  }
}
