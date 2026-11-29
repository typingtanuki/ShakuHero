package com.shaku.hero.audio

import com.shaku.hero.data.JvmAudioFileReader
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import org.junit.Assume.assumeTrue
import java.io.File
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SunRecordingTranscriptionTest {
  @Test
  fun preservesSunVibratoAndRejectsTheUnsupportedTransitionSubharmonic() {
    val source = File("../media/test_data/GOT-The-Suns-Warm-Embrace.wav")
    assumeTrue("Private Sun recording is not available", source.isFile)
    val digest = MessageDigest.getInstance("SHA-256").digest(source.readBytes())
    val fingerprint = digest.joinToString("") { value -> (value.toInt() and 0xff).toString(16).padStart(2, '0') }
    assertEquals("8192d6a06d4b419c75be018a44ab3b766b00553ce6c489dc1aee029335dcf833", fingerprint)
    val transcription =
      AudioFileTranscriber(JvmAudioFileReader()).transcribe(
        source.path,
        ShakuhachiLength.L_1_8,
        bpmOverride = 80,
        disableVolumeDynamics = true,
      )
    val events = timedEvents(transcription)
    val vibrato = events.filter { event -> event.startMs < 27_080L && event.endMs > 26_280L }
    assertEquals(1, vibrato.size, "Continuous source vibrato must not become meri/dai-meri note alternations: $vibrato")
    val beforeVibrato = events.last { event -> event.endMs <= vibrato.single().startMs }
    val afterVibrato = events.first { event -> event.startMs >= vibrato.single().endMs }
    val shift = interval(beforeVibrato.note) - 7
    assertTrue(shift in -6..6)
    assertEquals(9 + shift, interval(vibrato.single().note))
    assertEquals(
      21,
      events.indexOf(afterVibrato) + 1,
      "The human-labeled RI_M/OTSU should be event 21 at ${afterVibrato.startMs}–${afterVibrato.endMs} ms",
    )
    assertEquals(ShakuhachiNote.RI_M, afterVibrato.note.note)
    assertEquals(ShakuhachiRegister.OTSU, afterVibrato.note.register)

    val transition = events.filter { event -> event.startMs < 44_000L && event.endMs > 43_100L }
    assertEquals(
      listOf(21 + shift, 16 + shift),
      transition.map { event -> interval(event.note) },
      "The source transition must not contain a low-register subharmonic or artificial rest: $transition",
    )
    val rawVibrato =
      transcription.pitchContour.mapNotNull { point ->
        point.frequencyHz.takeIf { point.timeMs in 26_226.0..27_144.0 }
      }
    assertTrue(rawVibrato.min() < 475f && rawVibrato.max() > 490f, "Raw acoustic modulation must remain available for review")
    assertTrue(
      transcription.pitchContour.any { point -> point.timeMs in 43_250.0..43_550.0 && point.frequencyHz?.let { it in 200f..300f } == true },
      "The rejected raw pYIN period alias must remain visible as acoustic evidence",
    )
  }

  private fun interval(note: ShakuhachiNoteWithRegister): Int = note.note.intervalFromRo + note.register.registerShift

  private fun timedEvents(transcription: AudioTranscription): List<SourceEvent> {
    val events = ArrayList<SourceEvent>(transcription.notes.size)
    var position = transcription.leadingSilenceMs
    for (note in transcription.notes) {
      if (note.note == ShakuhachiNote.PHRASE_END) continue
      val duration = assertNotNull(note.measuredDurationMs)
      events.add(SourceEvent(position, position + duration, note))
      position += duration
    }
    return events
  }

  private data class SourceEvent(
    val startMs: Long,
    val endMs: Long,
    val note: ShakuhachiNoteWithRegister,
  )
}
