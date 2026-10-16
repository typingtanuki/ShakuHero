package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

private const val HALF_NOTE_UNITS = 8L
private const val THREE_WHOLE_NOTES_UNITS = 48L

internal fun ShakuhachiSong.withPhraseBreathPauses(): ShakuhachiSong {
  // Inferred pauses would shift the explicitly entered source timeline.
  if (kinkoScoreTiming != null) return this
  val notesWithPauses = mutableListOf<ShakuhachiNoteWithRegister>()
  val breathPositions = mutableListOf<Double>()
  var phraseUnits = 0L
  var sourcePosition = 0.0

  for (note in notes) {
    when (note.note) {
      ShakuhachiNote.PHRASE_END -> {
        val breathDuration = if (phraseUnits > THREE_WHOLE_NOTES_UNITS) HALF_NOTE_UNITS.toInt() else 0
        if (breathDuration > 0) breathPositions.add(sourcePosition)
        notesWithPauses.add(note.copy(noteDuration = breathDuration))
        phraseUnits = 0L
      }
      ShakuhachiNote.REST -> {
        notesWithPauses.add(note)
        phraseUnits =
          if (note.noteDuration > HALF_NOTE_UNITS) {
            0L
          } else {
            (phraseUnits - note.noteDuration).coerceAtLeast(0L)
          }
      }
      else -> {
        notesWithPauses.add(note)
        phraseUnits += note.noteDuration
      }
    }
    if (note.note != ShakuhachiNote.PHRASE_END) sourcePosition += note.noteDuration
  }

  if (phraseUnits > THREE_WHOLE_NOTES_UNITS) {
    breathPositions.add(sourcePosition)
    val register = notes.lastOrNull()?.register ?: return copy(notes = notesWithPauses)
    notesWithPauses.add(
      ShakuhachiNoteWithRegister(
        note = ShakuhachiNote.PHRASE_END,
        register = register,
        noteDuration = HALF_NOTE_UNITS.toInt(),
      ),
    )
  }

  fun shiftedPosition(position: Double) = position + breathPositions.count { it <= position } * HALF_NOTE_UNITS

  return copy(
    notes = notesWithPauses,
    tempoChanges = tempoChanges.map { it.copy(positionInSixteenths = shiftedPosition(it.positionInSixteenths)) },
    timeSignatureChanges = timeSignatureChanges.map { it.copy(positionInSixteenths = shiftedPosition(it.positionInSixteenths)) },
  )
}
