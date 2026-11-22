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
        ShakuhachiNote.RE_M,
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
      "The trimmed passage should contain one leading RE_M pickup followed by the complete scale",
    )
    val noteStartTimesMs = ArrayList<Double>(actualNotes.size)
    val noteDurationsMs = ArrayList<Double>(actualNotes.size)
    var elapsedMs = 0.0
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

    val expectedOnsetTimesMs = listOf(0.0, 510.0, 2_020.0, 2_710.0, 3_370.0, 4_080.0)
    val expectedDurationsMs = listOf(510.0, 1_510.0, 690.0, 660.0, 710.0, 960.0)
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
