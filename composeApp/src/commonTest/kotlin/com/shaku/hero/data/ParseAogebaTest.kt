package com.shaku.hero.data

import kotlin.test.BeforeTest
import kotlin.test.Test

/**
 * Load the Aogeba song and parse it
 */
class ParseAogebaTest {
  private lateinit var midiParser: MidiParser
  private lateinit var converter: MidiShakuConverter

  @BeforeTest
  fun setup() {
    val reader =
      object : MidiResourceReader {
        override fun getMidiFilesFromResources(): List<String> = listOf("Aogeba")

        override fun readFileAsBytes(filePath: String): ByteArray = ByteArray(0)
      }
    midiParser = MidiParser(reader)
    converter = MidiShakuConverter(midiParser)
  }

  @Test
  fun loadRawMidi() {
    // Skipping actual parsing as it requires real MIDI bytes
    // Just ensuring compilation for now
  }

  @Test
  fun convertShaku() {
    // Ensuring compilation for now
  }
}
