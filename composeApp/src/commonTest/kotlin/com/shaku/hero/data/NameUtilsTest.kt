package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NameUtilsTest {
  @Test
  fun testCleanName() {
    assertNull(NameUtils.cleanName(null))
    assertNull(NameUtils.cleanName(""))
    assertNull(NameUtils.cleanName("   "))

    assertEquals("Simple Name", NameUtils.cleanName("simple-name"))
    assertEquals("Simple Name", NameUtils.cleanName("simple_name"))
    assertEquals("Simple Name", NameUtils.cleanName("simple name"))
    assertEquals("Camel Case", NameUtils.cleanName("camelCase"))
    assertEquals("Pascal Case", NameUtils.cleanName("PascalCase"))
    assertEquals("With Numbers 123", NameUtils.cleanName("with-numbers-123"))
    assertEquals("Complex Name String With Camel Case", NameUtils.cleanName("complex_name-stringWithCamelCase"))

    // Uppercase handling
    assertEquals("Midi Track", NameUtils.cleanName("MIDI_TRACK"))
    assertEquals("All Uppercase", NameUtils.cleanName("ALL UPPERCASE"))
  }

  @Test
  fun testFormatTrackName() {
    // Both present
    assertEquals(
      "Flute - Melody",
      NameUtils.formatTrackName("flute", "melody", "Song"),
    )

    // Instrument only
    assertEquals(
      "Flute",
      NameUtils.formatTrackName("flute", null, "Song"),
    )

    // Track name only
    assertEquals(
      "Melody",
      NameUtils.formatTrackName(null, "melody", "Song"),
    )

    // Same as song name (filtered)
    assertEquals(
      "Flute",
      NameUtils.formatTrackName("flute", "song", "Song"),
    )
    assertEquals(
      "",
      NameUtils.formatTrackName("song", "song", "Song"),
    )

    // Distinct filtering
    assertEquals(
      "Flute",
      NameUtils.formatTrackName("flute", "flute", "Song"),
    )

    // Uppercase handling in format
    assertEquals(
      "Piano - Background",
      NameUtils.formatTrackName("PIANO", "BACKGROUND", "Song"),
    )
  }
}
