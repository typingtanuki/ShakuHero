package com.shaku.hero.viewmodel

import com.shaku.hero.data.AudioStreamInfo
import com.shaku.hero.data.JvmAudioFileReader
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AnnotationAudioResourceTest {
  @Test
  fun bundledGOTRecordingsAreReadableThroughTheAnnotationResourcePath() {
    val recordings =
      listOf(
        "GOT-Lament-of-the-Storm",
        "GOT-Shadows-In-The-Fog",
        "GOT-The-Suns-Warm-Embrace",
      )
    val reader = JvmAudioFileReader()

    recordings.forEach { recordingName ->
      var info: AudioStreamInfo? = null
      var sampleCount = 0
      reader.streamAudioFile(
        path = "annotation-audio://$recordingName.wav",
        onInfo = { audioInfo -> info = audioInfo },
        onSamples = { samples -> sampleCount += samples.size },
      )

      assertNotNull(info, "$recordingName audio info is missing")
      assertTrue(sampleCount > 0, "$recordingName has no decoded samples")
      assertTrue(info!!.sampleRate > 0)
      assertTrue((info!!.durationMs ?: 0L) > 0L)
    }
  }
}
