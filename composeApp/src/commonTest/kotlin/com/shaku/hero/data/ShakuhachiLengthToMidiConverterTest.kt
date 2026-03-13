package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertEquals

class ShakuhachiLengthToMidiConverterTest {
  @Test
  fun testLengthToRoMidiNote() {
    // Exact matches
    assertEquals(67, ShakuhachiLengthToMidiConverter.lengthToRoMidiNote(40.0f))
    assertEquals(60, ShakuhachiLengthToMidiConverter.lengthToRoMidiNote(62.5f))
    assertEquals(54, ShakuhachiLengthToMidiConverter.lengthToRoMidiNote(84.0f))

    // Closest matches
    assertEquals(67, ShakuhachiLengthToMidiConverter.lengthToRoMidiNote(41.0f))
    assertEquals(66, ShakuhachiLengthToMidiConverter.lengthToRoMidiNote(42.0f))
    assertEquals(60, ShakuhachiLengthToMidiConverter.lengthToRoMidiNote(62.0f))
  }

  @Test
  fun testLengthToRoNote() {
    assertEquals("G4", ShakuhachiLengthToMidiConverter.lengthToRoNote(40.0f))
    assertEquals("C4", ShakuhachiLengthToMidiConverter.lengthToRoNote(62.5f))
    assertEquals("F#3", ShakuhachiLengthToMidiConverter.lengthToRoNote(84.0f))
  }

  @Test
  fun testLengthToRoFrequency() {
    // G4 is approx 392 Hz
    val freq = ShakuhachiLengthToMidiConverter.lengthToRoFrequency(40.0f)
    assertEquals(391.99542f, freq, 0.01f)
  }
}
