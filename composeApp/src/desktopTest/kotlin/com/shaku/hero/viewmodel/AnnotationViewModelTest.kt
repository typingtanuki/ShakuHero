package com.shaku.hero.viewmodel

import com.shaku.hero.audio.AnnotationAudioPlayer
import com.shaku.hero.data.JvmMidiResourceReader
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.ShakuhachiSongDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AnnotationViewModelTest {
  @Test
  fun onlyRecordingsWithGOTAudioAreSelectableAndMarkersLogElapsedPlaybackTime() {
    val audioPlayer = FakeAnnotationAudioPlayer()
    val logs = mutableListOf<String>()
    val database = ShakuhachiSongDatabase(MidiShakuConverter(MidiParser(JvmMidiResourceReader())))
    val viewModel = AnnotationViewModel(database, audioPlayer, logs::add)

    assertEquals(
      setOf("lament-of-the-storm", "shadows-in-the-fog", "sun-warm-embrace"),
      viewModel.uiState.value.songs
        .map { song -> song.id }
        .toSet(),
    )
    val initialSong = viewModel.uiState.value.selectedSong
    assertNotNull(initialSong)
    viewModel.selectSong(database.getSongById("timing-test1")!!)
    assertEquals(initialSong, viewModel.uiState.value.selectedSong)

    val song = database.getSongById("sun-warm-embrace")!!
    viewModel.selectSong(song)
    viewModel.startPlayback()

    assertEquals("GOT-The-Suns-Warm-Embrace", audioPlayer.recordingName)
    assertEquals(0.5f, audioPlayer.speed)
    assertTrue(viewModel.uiState.value.isPlaying)
    listOf(
      AudioAnnotationAction.NOTE_START,
      AudioAnnotationAction.BETWEEN_NOTES,
      AudioAnnotationAction.NOTE_END,
      AudioAnnotationAction.ATARI,
      AudioAnnotationAction.VIBRATO,
    ).forEach(viewModel::record)

    assertEquals(5, viewModel.uiState.value.annotationCount)
    assertTrue(logs.first().contains("event=playback_start"))
    assertEquals(5, logs.drop(1).size)
    val markerLogs = logs.drop(1)
    assertTrue(markerLogs.all { line -> line.contains("songId=sun-warm-embrace") && line.contains(Regex("elapsedMs=\\d+")) })
    assertEquals(
      setOf("note_start", "between_notes", "note_end", "atari", "vibrato"),
      markerLogs.mapNotNull { line -> Regex("event=([^ ]+)").find(line)?.groupValues?.get(1) }.toSet(),
    )

    audioPlayer.finish()
    assertFalse(viewModel.uiState.value.isPlaying)
    assertEquals("Playback finished.", viewModel.uiState.value.status)
  }

  @Test
  fun allThreeGOTRecordingsArePackagedForAnnotation() {
    listOf(
      "GOT-Lament-of-the-Storm",
      "GOT-Shadows-In-The-Fog",
      "GOT-The-Suns-Warm-Embrace",
    ).forEach { recordingName ->
      val resource = javaClass.getResourceAsStream("/annotation-audio/$recordingName.wav")
      assertNotNull(resource, "$recordingName audio asset is missing").use { input ->
        assertEquals("RIFF", input.readNBytes(4).decodeToString())
      }
    }
  }

  private class FakeAnnotationAudioPlayer : AnnotationAudioPlayer {
    var recordingName: String? = null
    var speed: Float? = null
    private var onCompleted: (() -> Unit)? = null

    override fun play(
      recordingName: String,
      speed: Float,
      onStarted: () -> Unit,
      onCompleted: () -> Unit,
      onFailure: (String) -> Unit,
    ) {
      this.recordingName = recordingName
      this.speed = speed
      this.onCompleted = onCompleted
      onStarted()
    }

    override fun stop() {
      onCompleted = null
    }

    fun finish() {
      onCompleted?.invoke()
    }
  }
}
