package com.shaku.hero.audio

import com.shaku.hero.data.JvmMidiResourceReader
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KojoSyntheticTranscriptionTest {
  @Test
  fun generatedKojoNotesAreDetectedExactlyAtStandardOnePointEightPitches() {
    val song =
      MidiShakuConverter(MidiParser(JvmMidiResourceReader()))
        .processFile("kojo_no_tsuki.mid")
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

    assertEquals(expected, actual, "Synthetic Kojo note sequence should be detected without pitch errors")
  }

  private fun renderSong(
    notes: List<ShakuhachiNoteWithRegister>,
    sampleRate: Int,
    bpm: Int,
  ): FloatArray {
    val pitches = ShakuhachiPitchDatabase.getPitchesWithRegister(ShakuhachiLength.L_1_8)
    val generator = ToneGenerator(sampleRate.toFloat())
    val samplesPer16th = 60000.0 / bpm / 4.0 * sampleRate / 1000.0
    val samples = FloatArray(notes.sumOf { (it.noteDuration * samplesPer16th).roundToInt() })
    var sampleOffset = 0

    for (note in notes) {
      val durationSamples = (note.noteDuration * samplesPer16th).roundToInt()
      val pitch =
        if (note.note == ShakuhachiNote.REST || note.note == ShakuhachiNote.PHRASE_END) {
          null
        } else {
          pitches.firstOrNull { it.note == note.note && it.register == note.register }
        }
      if (pitch == null) {
        generator.isNoteActive = false
        generator.targetVolume = 0f
      } else {
        generator.targetFrequency = pitch.frequency
        generator.targetVolume = 1f
        generator.isNoteActive = true
      }
      repeat(durationSamples) {
        samples[sampleOffset++] = generator.nextSample().toFloat()
      }
    }
    return samples.copyOf(sampleOffset)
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
