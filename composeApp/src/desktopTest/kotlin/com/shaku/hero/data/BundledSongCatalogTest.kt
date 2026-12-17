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
    val convertedMidiSongs = MidiShakuConverter(MidiParser(sourceMidiReader)).loadMidiSongsFromMidi()
    val convertedSongs =
      applyBundledSongMetadata(
        convertedMidiSongs,
        File("../shakuhachi_and_catalog_tunes_v2.csv"),
      )
    val packagedSongs = MidiShakuConverter(MidiParser(jvmReader)).loadMidiSongs()

    assertTrue(convertedSongs.isNotEmpty())
    assertEquals(convertedSongs, packagedSongs)
    val kojoNoTsuki = packagedSongs.single { it.title == "Kojo No Tsuki" }
    assertEquals("荒城の月", kojoNoTsuki.japaneseTitle)
    assertEquals("Rentarō Taki", kojoNoTsuki.artist)
    assertEquals("20th century (1901)", kojoNoTsuki.century)
    assertEquals("Folk songs", packagedSongs.single { it.title == "Banzai Bushi" }.catalog)
    assertTrue(
      packagedSongs.all {
        !it.japaneseTitle.isNullOrBlank() && !it.catalog.isNullOrBlank() && !it.century.isNullOrBlank()
      },
      "Every bundled song needs its source catalog metadata",
    )
    assertTrue(
      packagedSongs.all { song -> song.catalog in setOf("Folk songs", "Modern", "Shakuhachi") },
      "Catalog metadata must use only the supported catalog choices",
    )
    assertTrue(kojoNoTsuki.matchesSearchQuery("Rentarō Taki"))
    assertTrue(kojoNoTsuki.matchesSearchQuery("Modern"))
    assertTrue(kojoNoTsuki.matchesSearchQuery("1901"))

    val notation =
      SongNotationParser.toNotationString(
        kojoNoTsuki.notes,
        kojoNoTsuki.title,
        metadata = SongNotationMetadata.fromSong(kojoNoTsuki),
      )
    val importedNotation = SongNotationParser.parseSongText(notation)
    assertEquals(kojoNoTsuki.title, importedNotation.title)
    assertEquals(kojoNoTsuki.japaneseTitle, importedNotation.japaneseTitle)
    assertEquals(kojoNoTsuki.school, importedNotation.school)
    assertEquals(kojoNoTsuki.catalog, importedNotation.catalog)
    assertEquals(kojoNoTsuki.century, importedNotation.century)
    assertEquals(kojoNoTsuki.artist, importedNotation.artist)

    val yuuyakeVersions = packagedSongs.filter { it.title == "Yuuyake Koyake" }
    val yuuyakeStrings = yuuyakeVersions.single { it.versionLabel?.contains("String Ensemble 1") == true }
    assertEquals("夕焼け小焼け - ストリングス 1", yuuyakeStrings.japaneseTitle)
    assertEquals("Folk songs", yuuyakeStrings.catalog)
    assertEquals("Traditional / Anonymous", yuuyakeStrings.artist)
    val yuuyakeGuitar = yuuyakeVersions.single { it.versionLabel?.contains("Nylon String Guitar") == true }
    assertEquals("夕焼け小焼け - ナイロン弦ギター", yuuyakeGuitar.japaneseTitle)
    assertEquals("Modern", yuuyakeGuitar.catalog)
    assertEquals("Shin Kusakawa / Uryū Takano", yuuyakeGuitar.artist)
    val kokirikoVersions = packagedSongs.filter { it.title == "Kokiriko Bushi" }
    assertEquals(listOf("こきりこ節 - ハーモニカ 1", "こきりこ節 - ハーモニカ 2"), kokirikoVersions.map { it.japaneseTitle })
    val duplicateTitleGroups = packagedSongs.groupBy { it.title }.values.filter { it.size > 1 }
    assertTrue(duplicateTitleGroups.isNotEmpty(), "Expected bundled MIDI songs with multiple versions")
    duplicateTitleGroups.forEach { versions ->
      val versionLabels = versions.mapNotNull { it.versionLabel }.toSet()
      assertEquals(versions.size, versionLabels.size, "Versions of ${versions.first().title} need unique labels")
    }
  }

  @Test
  fun schoolMetadataCanBeUsedBySchoolFilters() {
    val song =
      applyBundledSongMetadata(
        listOf(ShakuhachiSong(id = "hifumi", title = "Hifumi Hachigaeshi no Shirabe", notes = emptyList())),
        File("../shakuhachi_and_catalog_tunes_v2.csv"),
      ).single()

    assertEquals("Kinko-ryū", song.school)
    assertTrue(song.matchesSearchQuery("Kinko-ryū"))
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
