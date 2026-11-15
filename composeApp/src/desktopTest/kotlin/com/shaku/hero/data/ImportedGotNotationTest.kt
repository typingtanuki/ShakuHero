package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class ImportedGotNotationTest {
  @Test
  fun importedGotAudioTranscriptionsLoadFromGeneratedResources() {
    val songDatabase = ShakuhachiSongDatabase(MidiShakuConverter(MidiParser(JvmMidiResourceReader())))
    val importedSongs = songDatabase.getMidiShakuConverter().loadImportedNotationSongs()
    assertEquals(3, importedSongs.size)

    listOf("lament-of-the-storm", "shadows-in-the-fog", "sun-warm-embrace").forEach { targetId ->
      val resourceName = targetFileSuffix(targetId)
      val importedSong =
        assertNotNull(importedSongs.singleOrNull { song -> song.id == "imported-notation:$resourceName" })
      val referenceSong = assertNotNull(songDatabase.getSongById(targetId))
      val loadedImportedSong = songDatabase.loadSongForPlayback(importedSong)
      val indexedEvents = importedSong.notes.map { note -> "${note.note}/${note.register}/${note.noteDuration}" }
      val resourceEvents = loadedImportedSong.notes.map { note -> "${note.note}/${note.register}/${note.noteDuration}" }

      assertEquals(SongSource.IMPORTED, importedSong.source, "$targetId imported source")
      assertEquals("import/$resourceName", importedSong.notationResourcePath, "$targetId resource path")
      assertEquals(SongSource.BUNDLED, referenceSong.source, "$targetId human target remains bundled")
      assertEquals("audio-transcription", importedSong.versionLabel, "$targetId import label")
      assertEquals(indexedEvents, resourceEvents, "$targetId notation resource notes")
    }
  }

  private fun targetFileSuffix(targetId: String): String =
    when (targetId) {
      "lament-of-the-storm" -> "GOT-Lament-of-the-Storm__audio-transcription.txt"
      "shadows-in-the-fog" -> "GOT-Shadows-In-The-Fog__audio-transcription.txt"
      "sun-warm-embrace" -> "GOT-The-Suns-Warm-Embrace__audio-transcription.txt"
      else -> error("Unknown GOT target: $targetId")
    }
}
