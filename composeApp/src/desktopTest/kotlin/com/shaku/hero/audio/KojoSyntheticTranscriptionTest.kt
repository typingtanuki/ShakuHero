package com.shaku.hero.audio

import com.shaku.hero.data.JvmMidiResourceReader
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiPitchFitMode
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
    val length = ShakuhachiLength.L_1_8
    val song =
      MidiShakuConverter(MidiParser(JvmMidiResourceReader()))
        .processImportedFile("Kojo No Tsuki.mid", pitchFitMode = MidiPitchFitMode.SELECTED_LENGTH, selectedLength = length)
        .candidates
        .firstOrNull()
        ?.song
    assertTrue(song != null && song.notes.isNotEmpty(), "Kojo MIDI produced no reference notes")

    val sampleRate = 22050
    val bpm = 60
    val expected = collapseRepeatedNotes(song.notes)
    val samples = ToneGeneratorTestRenderer.renderNotes(song.notes, length, bpm, sampleRate)
    val detected =
      FluteTranscriptionEngine().transcribe(
        samples,
        sampleRate,
        FluteTranscriptionEngine.TranscriptionConfig(length, bpm),
      )
    val actual = collapseRepeatedNotes(detected)

    assertEquals(expected, actual, "Synthetic Kojo note sequence should be detected without pitch errors")
  }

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
