package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BundledSongCatalogTest {
  @Test
  fun generatedCatalogMatchesRuntimeMidiConversion() {
    val converter = MidiShakuConverter(MidiParser(JvmMidiResourceReader()))
    val convertedSongs = converter.loadMidiSongsFromMidi()
    val packagedSongs = converter.loadMidiSongs()

    assertTrue(convertedSongs.isNotEmpty())
    assertEquals(convertedSongs, packagedSongs)
  }
}
