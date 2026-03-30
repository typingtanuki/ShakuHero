package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class NoteFrequencyConverterTest {
  @Test
  fun testA4Frequency() {
    // A4 should be exactly 440 Hz
    val freq = NoteFrequencyConverter.noteToFrequency("A4")
    assertEquals(440.0f, freq, 0.1f)
  }

  @Test
  fun testC4Frequency() {
    // C4 is approximately 261.63 Hz
    val freq = NoteFrequencyConverter.noteToFrequency("C4")
    assertEquals(261.63f, freq, 0.5f)
  }

  @Test
  fun testNoteWithoutOctaveDefaultsTo4() {
    // C without octave should default to C4 (261.63 Hz)
    val freq = NoteFrequencyConverter.noteToFrequency("C")
    assertEquals(261.63f, freq, 0.5f)
  }

  @Test
  fun testSharpNotes() {
    // D#4 should be approximately 311.13 Hz (standard tuning with A4=440Hz)
    val freq = NoteFrequencyConverter.noteToFrequency("D#4")
    assertEquals(311.13f, freq, 0.5f)
  }

  @Test
  fun testFlatNotes() {
    // D# and Eb should be the same frequency (both represent the same pitch)
    val dSharp = NoteFrequencyConverter.noteToFrequency("D#4")
    val eFlat = NoteFrequencyConverter.noteToFrequency("Eb4")
    assertEquals(dSharp, eFlat, 0.1f)
  }

  @Test
  fun testFrequencyToNoteA4() {
    // 440 Hz should convert back to A4
    val note = NoteFrequencyConverter.frequencyToNote(440.0f)
    assertEquals("A4", note)
  }

  @Test
  fun testFrequencyToNoteC4() {
    // 261.63 Hz should convert to C4
    val note = NoteFrequencyConverter.frequencyToNote(261.63f)
    assertEquals("C4", note)
  }

  @Test
  fun testRoundTripConversion() {
    // Test that converting note to frequency and back gives the same note
    val notes = listOf("C4", "D#4", "F5", "G3", "A#2")
    for (note in notes) {
      val freq = NoteFrequencyConverter.noteToFrequency(note)
      val convertedNote = NoteFrequencyConverter.frequencyToNote(freq)
      assertEquals(note, convertedNote)
    }
  }

  @Test
  fun testMidiNoteConversion() {
    // A4 is MIDI note 69
    val midiNote = NoteFrequencyConverter.noteToMidiNote("A4")
    assertEquals(69, midiNote)
  }

  @Test
  fun testMidiNoteToFrequency() {
    // MIDI note 69 should be A4 (440 Hz)
    val freq = NoteFrequencyConverter.midiNoteToFrequency(69)
    assertEquals(440.0f, freq, 0.1f)
  }

  @Test
  fun testInvalidNoteThrowsException() {
    // Invalid note names should throw exceptions
    assertFailsWith<IllegalArgumentException> {
      NoteFrequencyConverter.noteToFrequency("H4")
    }

    assertFailsWith<IllegalArgumentException> {
      NoteFrequencyConverter.noteToFrequency("X")
    }
  }

  @Test
  fun testGetNotesInOctave() {
    // Octave 4 should have 12 notes
    val notes = NoteFrequencyConverter.getNotesInOctave(4)
    assertEquals(12, notes.size)

    // First note should be C4
    assertEquals("C4", notes[0].name)
  }

  @Test
  fun testGetAllNotes() {
    // Should return notes across multiple octaves
    val notes = NoteFrequencyConverter.getAllNotes(3, 5)
    assertEquals(36, notes.size) // 3 octaves * 12 notes each
  }

  @Test
  fun testNoteCaseInsensitive() {
    // Note names should be case insensitive
    val lower = NoteFrequencyConverter.noteToFrequency("a4")
    val upper = NoteFrequencyConverter.noteToFrequency("A4")
    assertEquals(lower, upper)
  }

  @Test
  fun testFrequencyToMidiNoteRejectsNonPositive() {
    assertFailsWith<IllegalArgumentException> {
      NoteFrequencyConverter.frequencyToMidiNote(0.0f)
    }
    assertFailsWith<IllegalArgumentException> {
      NoteFrequencyConverter.frequencyToMidiNote(-1.0f)
    }
  }

  @Test
  fun testMidiNoteToFrequencyBounds() {
    assertFailsWith<IllegalArgumentException> {
      NoteFrequencyConverter.midiNoteToFrequency(-1)
    }
    assertFailsWith<IllegalArgumentException> {
      NoteFrequencyConverter.midiNoteToFrequency(128)
    }
  }

  @Test
  fun testMidiNoteToNoteBounds() {
    assertFailsWith<IllegalArgumentException> {
      NoteFrequencyConverter.midiNoteToNote(-1)
    }
    assertFailsWith<IllegalArgumentException> {
      NoteFrequencyConverter.midiNoteToNote(128)
    }
  }

  @Test
  fun testGetWesternNoteNameFromMidiBounds() {
    assertFailsWith<IllegalArgumentException> {
      NoteFrequencyConverter.getWesternNoteNameFromMidi(-1)
    }
    assertFailsWith<IllegalArgumentException> {
      NoteFrequencyConverter.getWesternNoteNameFromMidi(128)
    }
  }

  @Test
  fun testFlatNoteToMidiNormalizesToSharp() {
    // Eb4 should map to D#4 (MIDI 63)
    assertEquals(63, NoteFrequencyConverter.noteToMidiNote("Eb4"))
    assertEquals(63, NoteFrequencyConverter.noteToMidiNote("D#4"))
  }
}
