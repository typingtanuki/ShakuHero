package com.shaku.hero.audio

import com.shaku.hero.data.AudioFileReader
import com.shaku.hero.data.AudioStreamInfo
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals

class AudioFileTranscriberTest {
  @Test
  fun mergesInteriorDetectorGapsIntoPreviousPitchAndKeepsBoundaryRests() {
    val transcriber =
      AudioFileTranscriber(
        object : AudioFileReader {
          override fun streamAudioFile(
            path: String,
            onInfo: (AudioStreamInfo) -> Unit,
            onSamples: (FloatArray) -> Unit,
          ) = Unit
        },
      )
    val notes =
      listOf(
        note(ShakuhachiNote.REST, 1, 100L),
        note(ShakuhachiNote.RO, 2, 500L),
        note(ShakuhachiNote.REST, 1, 150L),
        note(ShakuhachiNote.RE, 3, 750L),
        note(ShakuhachiNote.REST, 1, 100L),
      )

    assertEquals(
      listOf(
        note(ShakuhachiNote.REST, 1, 100L),
        note(ShakuhachiNote.RO, 3, 650L),
        note(ShakuhachiNote.RE, 3, 750L),
        note(ShakuhachiNote.REST, 1, 100L),
      ),
      transcriber.mergeInternalRestGaps(notes),
    )
  }

  private fun note(
    note: ShakuhachiNote,
    duration: Int,
    measuredDurationMs: Long,
  ) = ShakuhachiNoteWithRegister(
    note = note,
    register = ShakuhachiRegister.OTSU,
    noteDuration = duration,
    measuredDurationMs = measuredDurationMs,
  )
}
