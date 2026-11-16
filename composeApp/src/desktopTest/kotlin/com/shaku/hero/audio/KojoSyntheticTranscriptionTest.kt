package com.shaku.hero.audio

import com.shaku.hero.data.JvmMidiResourceReader
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KojoSyntheticTranscriptionTest {
  @Test
  fun generatedKojoNotesAreDetectedExactlyAtStandardOnePointEightPitches() {
    val song =
      MidiShakuConverter(MidiParser(JvmMidiResourceReader()))
        .processFile("Kojo No Tsuki.mid")
        .firstOrNull()
    assertTrue(song != null && song.notes.isNotEmpty(), "Kojo MIDI produced no reference notes")

    val sampleRate = 22050
    val bpm = 60
    val expected = collapseRepeatedNotes(song.notes)
    val samples = renderSong(song.notes, sampleRate, bpm)
    val detected =
      FluteTranscriptionEngine().transcribe(
        samples,
        sampleRate,
        FluteTranscriptionEngine.TranscriptionConfig(ShakuhachiLength.L_1_8, bpm),
      )
    val actual = collapseRepeatedNotes(detected)
    println("SOURCE EVENTS: " + song.notes.joinToString("\n"))
    println("DETECTED EVENTS: " + detected.joinToString("\n"))

    assertEquals(expected, actual, "Synthetic Kojo note sequence should be detected without pitch errors")
  }

  private fun renderSong(
    notes: List<ShakuhachiNoteWithRegister>,
    sampleRate: Int,
    bpm: Int,
  ): FloatArray = ToneGeneratorTestRenderer.renderNotes(notes, ShakuhachiLength.L_1_8, bpm, sampleRate)

  private fun collapseRepeatedNotes(notes: List<ShakuhachiNoteWithRegister>): List<NotePitch> =
    notes
      .filter { it.note != ShakuhachiNote.PHRASE_END }
      .map { note ->
        NotePitch(note.note, note.register.takeUnless { note.note == ShakuhachiNote.REST })
      }.fold(mutableListOf<NotePitch>()) { result, pitch ->
        if (result.lastOrNull() != pitch) result.add(pitch)
        result
      }.filter { it.note != ShakuhachiNote.REST }

  private data class NotePitch(
    val note: ShakuhachiNote,
    val register: com.shaku.hero.data.ShakuhachiRegister?,
  )
}
