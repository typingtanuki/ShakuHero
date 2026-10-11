package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

internal fun mergeBriefPitchExcursions(notes: List<ShakuhachiNoteWithRegister>): List<ShakuhachiNoteWithRegister> {
  if (notes.size < 3) return notes

  // ponytail: one sixteenth is the model's shortest duration; filter only excursions bracketed by sustained identical pitches.
  val filtered = ArrayList<ShakuhachiNoteWithRegister>(notes.size)
  filtered.add(notes.first())
  var index = 1
  while (index < notes.size) {
    val previous = filtered.last()
    val transient = notes[index]
    val next = notes.getOrNull(index + 1)
    if (
      previous.noteDuration > 1 &&
      previous.note != ShakuhachiNote.REST &&
      previous.note != ShakuhachiNote.PHRASE_END &&
      transient.noteDuration == 1 &&
      transient.note != ShakuhachiNote.REST &&
      transient.note != ShakuhachiNote.PHRASE_END &&
      next != null &&
      next.noteDuration > 1 &&
      next.note == previous.note &&
      next.register == previous.register
    ) {
      filtered[filtered.lastIndex] =
        previous.copy(noteDuration = previous.noteDuration + transient.noteDuration + next.noteDuration)
      index += 2
    } else {
      filtered.add(transient)
      index++
    }
  }
  return filtered
}
