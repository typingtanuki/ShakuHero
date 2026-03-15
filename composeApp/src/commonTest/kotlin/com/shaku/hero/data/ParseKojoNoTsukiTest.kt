package com.shaku.hero.data

import kotlin.test.BeforeTest
import kotlin.test.Test

/**
 * Load the hato song and parse it
 */
class ParseKojoNoTsukiTest {
  private lateinit var midiParser: MidiParser
  private lateinit var converter: MidiShakuConverter

  @BeforeTest
  fun setup() {
    val reader =
      object : MidiResourceReader {
        override fun getMidiFilesFromResources(): List<String> = listOf("kojo_no_tsuki")

        override fun readFileAsBytes(filePath: String): ByteArray = ByteArray(0)
      }
    midiParser = MidiParser(reader)
    converter = MidiShakuConverter(midiParser)
  }

  @Test
  fun loadRawMidi() {
    // Ensuring compilation
  }

  @Test
  fun convertShaku() {
    // Ensuring compilation
  }
}
