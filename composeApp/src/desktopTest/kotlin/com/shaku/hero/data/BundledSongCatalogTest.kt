package com.shaku.hero.data

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BundledSongCatalogTest {
  @Test
  fun generatedCatalogMatchesRuntimeMidiConversion() {
    val sourceMidiFiles =
      File("src/commonMain/resources/midi")
        .listFiles { _, name -> name.endsWith(".mid") }
        ?.map { it.name.removeSuffix(".mid") }
        .orEmpty()
    val jvmReader = JvmMidiResourceReader()
    val sourceMidiReader =
      object : MidiResourceReader {
        override fun getMidiFilesFromResources(): List<String> = sourceMidiFiles

        override fun readFileAsBytes(filePath: String): ByteArray = jvmReader.readFileAsBytes(filePath)
      }
    val convertedSongs = MidiShakuConverter(MidiParser(sourceMidiReader)).loadMidiSongsFromMidi()
    val packagedSongs = MidiShakuConverter(MidiParser(jvmReader)).loadMidiSongs()

    assertTrue(convertedSongs.isNotEmpty())
    assertEquals(convertedSongs, packagedSongs)
    val duplicateTitleGroups = packagedSongs.groupBy { it.title }.values.filter { it.size > 1 }
    assertTrue(duplicateTitleGroups.isNotEmpty(), "Expected bundled MIDI songs with multiple versions")
    duplicateTitleGroups.forEach { versions ->
      val versionLabels = versions.mapNotNull { it.versionLabel }.toSet()
      assertEquals(versions.size, versionLabels.size, "Versions of ${versions.first().title} need unique labels")
    }
  }

  @Test
  fun generatedCatalogLoadsWithoutRawMidiResources() {
    val jvmReader = JvmMidiResourceReader()
    val catalogOnlyReader =
      object : MidiResourceReader {
        override fun getMidiFilesFromResources(): List<String> = emptyList()

        override fun readFileAsBytes(filePath: String): ByteArray = jvmReader.readFileAsBytes(filePath)
      }

    assertTrue(MidiShakuConverter(MidiParser(catalogOnlyReader)).loadMidiSongs().isNotEmpty())
  }
}
