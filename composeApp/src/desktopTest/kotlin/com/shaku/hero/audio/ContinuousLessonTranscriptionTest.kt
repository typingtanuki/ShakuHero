package com.shaku.hero.audio

import com.shaku.hero.data.JvmAudioFileReader
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import org.junit.Assume.assumeTrue
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ContinuousLessonTranscriptionTest {
  @Test
  fun knownLengthLessonTranscribesAllLabeledNotesAndTimings() {
    val fixtureDirectory = File("../media/test_data/shakuhachi-basic-notes-1.8")
    val recording = File(fixtureDirectory, "basic-scale-passage.wav")
    assumeTrue(
      "Create the speech-trimmed REIROH scale audio at ${recording.path} to run this local transcription test.",
      recording.isFile,
    )
    val audioReader = JvmAudioFileReader()
    var durationMs: Long? = null
    audioReader.streamAudioFile(
      path = recording.path,
      onInfo = { info -> durationMs = info.durationMs },
      onSamples = { _ -> },
    )
    val measuredDurationMs = durationMs ?: error("WAV decoder did not report the trimmed clip duration")
    assertTrue(
      measuredDurationMs in 6_350L..6_450L,
      "Expected a 6.4-second scale crop; decoded duration was ${measuredDurationMs}ms",
    )

    val transcription =
      AudioFileTranscriber(audioReader).transcribe(
        recording.path,
        ShakuhachiLength.L_1_8,
        lengthSelectionMode = TranscriptionLengthMode.KNOWN_LENGTH,
      )
    assertEquals(
      ShakuhachiLength.L_1_8,
      transcription.length,
      "The continuous recording is performed on a standard 1.8 shakuhachi",
    )
    val expectedNotes =
      listOf(
        ShakuhachiNote.RO,
        ShakuhachiNote.TSU,
        ShakuhachiNote.RE,
        ShakuhachiNote.CHI,
        ShakuhachiNote.RI,
      )
    val actualNotes =
      transcription.untransposedNotes
        .filter { note -> note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END }
        .map { note -> note.note }
    assertEquals(
      expectedNotes,
      actualNotes,
      "Voice and music precede the shakuhachi entry; the passage should contain the labeled five-note scale",
    )
    val noteStartTimesMs = ArrayList<Double>(actualNotes.size)
    val noteDurationsMs = ArrayList<Double>(actualNotes.size)
    var elapsedMs = transcription.leadingSilenceMs.toDouble()
    transcription.untransposedNotes.forEach { note ->
      val durationMs =
        note.measuredDurationMs?.toDouble()
          ?: note.noteDuration * 15_000.0 / transcription.bpm
      if (note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END) {
        noteStartTimesMs.add(elapsedMs)
        noteDurationsMs.add(durationMs)
      }
      elapsedMs += durationMs
    }

    val expectedOnsetTimesMs = listOf(2_275.0, 3_401.0, 4_086.0, 4_760.0, 5_433.0)
    val expectedDurationsMs = listOf(1_126.0, 685.0, 674.0, 673.0, 924.0)
    val timingToleranceMs = 250.0
    assertEquals(expectedNotes.size, noteStartTimesMs.size)
    expectedNotes.indices.forEach { index ->
      assertTrue(
        abs(noteStartTimesMs[index] - expectedOnsetTimesMs[index]) <= timingToleranceMs,
        "${expectedNotes[index]} onset ${noteStartTimesMs[index]}ms differs from reference " +
          "${expectedOnsetTimesMs[index]}ms by more than ${timingToleranceMs}ms",
      )
      assertTrue(
        abs(noteDurationsMs[index] - expectedDurationsMs[index]) <= timingToleranceMs,
        "${expectedNotes[index]} duration ${noteDurationsMs[index]}ms differs from reference " +
          "${expectedDurationsMs[index]}ms by more than ${timingToleranceMs}ms",
      )
    }
  }
}
