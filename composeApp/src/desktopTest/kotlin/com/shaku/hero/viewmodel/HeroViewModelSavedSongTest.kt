package com.shaku.hero.viewmodel

import com.shaku.hero.audio.GoertzelNoteDetector
import com.shaku.hero.data.InMemoryAppPreferences
import com.shaku.hero.data.InMemorySavedSongStorage
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiResourceReader
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.ShakuhachiSongDatabase
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals

class HeroViewModelSavedSongTest {
  @Test
  fun savesSelectedSongWithItsEnteredTitleAndDeletesIt() =
    runBlocking {
      val reader =
        object : MidiResourceReader {
          override fun getMidiFilesFromResources(): List<String> = emptyList()

          override fun readFileAsBytes(filePath: String): ByteArray = ByteArray(0)
        }
      val storage = InMemorySavedSongStorage()
      val viewModel =
        HeroViewModel(
          audioCapture = FakeAudioCapture(),
          expectedNoteDetector = GoertzelNoteDetector(),
          preferences = InMemoryAppPreferences(),
          songDatabase = ShakuhachiSongDatabase(MidiShakuConverter(MidiParser(reader))),
          audioFileReader = FakeAudioFileReader(),
          savedSongStorage = storage,
        )

      try {
        withTimeout(3000) { viewModel.uiState.first { it.availableSongs.isNotEmpty() } }
        val importedSong =
          ShakuhachiSong(
            id = "imported_test",
            title = "Imported song",
            notes = listOf(ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 4)),
          )
        viewModel.selectSong(importedSong)
        withTimeout(3000) { viewModel.uiState.first { it.showSongPlayback } }
        viewModel.saveSelectedSong("  My title  ")

        val savedSong =
          withTimeout(3000) {
            viewModel.uiState
              .first { it.savedSongs.isNotEmpty() }
              .savedSongs
              .single()
          }
        assertEquals("My title", savedSong.title)
        assertEquals(importedSong.notes, savedSong.notes)
        assertEquals(savedSong, viewModel.uiState.value.selectedSong)

        viewModel.deleteSavedSong(savedSong.id)
        withTimeout(3000) { viewModel.uiState.first { it.savedSongs.isEmpty() } }
        assertEquals(emptyList(), storage.load())
      } finally {
        viewModel.cleanup()
      }
    }
}
