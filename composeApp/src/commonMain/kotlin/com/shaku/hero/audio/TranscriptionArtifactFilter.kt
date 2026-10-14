package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

private const val MAX_TRANSIENT_DURATION_MS = 200L

internal fun mergeBriefPitchExcursions(notes: List<ShakuhachiNoteWithRegister>): List<ShakuhachiNoteWithRegister> {
  if (notes.size < 3) return notes

  // shortcut: merges pitch blips up to 200ms between sustained identical pitches; upgrade with onset evidence to distinguish genuine short notes.
  val filtered = ArrayList<ShakuhachiNoteWithRegister>(notes.size)
  filtered.add(notes.first())
  var index = 1
  while (index < notes.size) {
    val previous = filtered.last()
    val transient = notes[index]
    val next = notes.getOrNull(index + 1)
    val previousSustained = previous.measuredDurationMs?.let { it > MAX_TRANSIENT_DURATION_MS } ?: (previous.noteDuration > 1)
    val transientShort = transient.measuredDurationMs?.let { it <= MAX_TRANSIENT_DURATION_MS } ?: (transient.noteDuration == 1)
    val nextSustained =
      if (next == null) {
        false
      } else {
        next.measuredDurationMs?.let { it > MAX_TRANSIENT_DURATION_MS } ?: (next.noteDuration > 1)
      }
    if (
      previousSustained &&
      previous.note != ShakuhachiNote.REST &&
      previous.note != ShakuhachiNote.PHRASE_END &&
      transientShort &&
      transient.note != ShakuhachiNote.REST &&
      transient.note != ShakuhachiNote.PHRASE_END &&
      next != null &&
      nextSustained &&
      next.note == previous.note &&
      next.register == previous.register
    ) {
      val measuredDurationMs =
        if (previous.measuredDurationMs != null && transient.measuredDurationMs != null && next.measuredDurationMs != null) {
          previous.measuredDurationMs + transient.measuredDurationMs + next.measuredDurationMs
        } else {
          previous.measuredDurationMs
        }
      filtered[filtered.lastIndex] =
        previous.copy(
          noteDuration = previous.noteDuration + transient.noteDuration + next.noteDuration,
          measuredDurationMs = measuredDurationMs,
        )
      index += 2
    } else {
      filtered.add(transient)
      index++
    }
  }
  return filtered
}
