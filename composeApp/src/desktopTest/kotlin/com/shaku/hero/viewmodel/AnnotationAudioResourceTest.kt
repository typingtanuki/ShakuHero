package com.shaku.hero.viewmodel

import com.shaku.hero.data.AudioStreamInfo
import com.shaku.hero.data.JvmAudioFileReader
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiResourceReader
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.ShakuhachiSongDatabase
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AnnotationAudioResourceTest {
  @Test
  fun bundledAnnotationRecordingsAreReadableThroughTheAnnotationResourcePath() {
    val recordings =
      listOf(
        "GOT-Lament-of-the-Storm",
        "GOT-Shadows-In-The-Fog",
        "GOT-The-Suns-Warm-Embrace",
        "Taizan-ha-San-ya",
        "Taizan-ha-Asuka-Reibo",
        "Taizan-ha-Taki-Ochi",
      )
    val gotSongIdsByRecordingName =
      mapOf(
        "GOT-Lament-of-the-Storm" to "lament-of-the-storm",
        "GOT-Shadows-In-The-Fog" to "shadows-in-the-fog",
        "GOT-The-Suns-Warm-Embrace" to "sun-warm-embrace",
      )
    val resourceReader =
      object : MidiResourceReader {
        override fun getMidiFilesFromResources(): List<String> = emptyList()

        override fun readFileAsBytes(filePath: String): ByteArray =
          if (filePath == "bundled-songs.json" || filePath == "imported-notation-index.json") "[]".encodeToByteArray() else ByteArray(0)
      }
    val songDatabase = ShakuhachiSongDatabase(MidiShakuConverter(MidiParser(resourceReader)))
    val reader = JvmAudioFileReader()

    recordings.forEach { recordingName ->
      var info: AudioStreamInfo? = null
      var sampleCount = 0
      reader.streamAudioFile(
        path = "annotation-audio://$recordingName.wav",
        onInfo = { audioInfo -> info = audioInfo },
        onSamples = { samples -> sampleCount += samples.size },
      )

      val audioInfo = assertNotNull(info, "$recordingName audio info is missing")
      assertTrue(sampleCount > 0, "$recordingName has no decoded samples")
      assertTrue(audioInfo.sampleRate > 0)
      val durationMs = audioInfo.durationMs ?: 0L
      assertTrue(durationMs > 0L)

      val songId = gotSongIdsByRecordingName[recordingName]
      if (songId != null) {
        val song = songDatabase.getAllSongs().first { candidate -> candidate.id == songId }
        val repeatedScoreEndMs =
          AnnotationTimelineEditor
            .fromHumanReference(song, ANNOTATION_BPM, 0L)
            .maxOf { event -> event.endMs }
        assertTrue(
          repeatedScoreEndMs <= durationMs,
          "$songId two-pass score ends at $repeatedScoreEndMs ms after the $durationMs ms recording.",
        )
      }
    }
  }
}
