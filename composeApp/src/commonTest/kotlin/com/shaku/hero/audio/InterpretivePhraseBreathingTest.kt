package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.SongTempoChange
import com.shaku.hero.data.SongTimeSignatureChange
import com.shaku.hero.data.TimeSignature
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals

class InterpretivePhraseBreathingTest {
  @Test
  fun addsHalfNotePauseOnlyAfterMoreThanThreeWholeNotes() {
    val exactThreshold = song(note(48), phraseEnd()).withInterpretiveBreathPauses()
    val overThreshold = song(note(49), phraseEnd()).withInterpretiveBreathPauses()

    assertEquals(0, exactThreshold.notes.last().noteDuration)
    assertEquals(8, overThreshold.notes.last().noteDuration)
  }

  @Test
  fun shortRestsSubtractAndLongRestsResetPhraseDuration() {
    val shortRest = song(note(56), rest(4), note(1), phraseEnd()).withInterpretiveBreathPauses()
    val longRest = song(note(49), rest(9), note(48), phraseEnd()).withInterpretiveBreathPauses()

    assertEquals(8, shortRest.notes.last().noteDuration)
    assertEquals(0, longRest.notes.last().noteDuration)
  }

  @Test
  fun resetsDurationAtPhraseBoundariesAndAddsPauseToFinalPhrase() {
    val withPhraseBoundary = song(note(49), phraseEnd(), note(48), phraseEnd()).withInterpretiveBreathPauses()
    val unterminatedPhrase = song(note(49)).withInterpretiveBreathPauses()

    assertEquals(listOf(8, 0), withPhraseBoundary.notes.filter { it.note == ShakuhachiNote.PHRASE_END }.map { it.noteDuration })
    assertEquals(8, unterminatedPhrase.notes.last().noteDuration)
    assertEquals(ShakuhachiNote.PHRASE_END, unterminatedPhrase.notes.last().note)
  }

  @Test
  fun shiftsTempoAndMeterChangesAfterInsertedBreaths() {
    val song =
      ShakuhachiSong(
        id = "song",
        title = "Song",
        notes = listOf(note(49), phraseEnd(), note(4)),
        tempoChanges = listOf(SongTempoChange(positionInSixteenths = 49.0, beatsPerMinute = 90f)),
        timeSignatureChanges =
          listOf(
            SongTimeSignatureChange(
              positionInSixteenths = 49.0,
              timeSignature = TimeSignature(3, 4),
            ),
          ),
      )

    val transformed = song.withInterpretiveBreathPauses()

    assertEquals(57.0, transformed.tempoChanges.single().positionInSixteenths)
    assertEquals(57.0, transformed.timeSignatureChanges.single().positionInSixteenths)
  }

  private fun song(vararg notes: ShakuhachiNoteWithRegister) = ShakuhachiSong(id = "song", title = "Song", notes = notes.toList())

  private fun note(duration: Int) = ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = duration)

  private fun rest(duration: Int) = ShakuhachiNoteWithRegister(ShakuhachiNote.REST, ShakuhachiRegister.OTSU, noteDuration = duration)

  private fun phraseEnd() = ShakuhachiNoteWithRegister(ShakuhachiNote.PHRASE_END, ShakuhachiRegister.OTSU, noteDuration = 0)
}
