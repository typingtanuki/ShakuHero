package com.shaku.hero.data.notation

import com.shaku.hero.data.ShakuhachiNote

class WesternNotation {
  fun getNoteDurationMarkup(
    note: ShakuhachiNote,
    noteDuration: Int,
    prevTotalDuration: Int,
    hasTremolo: Boolean = false,
  ): DurationMarkup {
    // Basic mapping for dots if we were using dots, but Western usually uses different symbols.
    // For now keep it simple or follow settings.
    val isDotted = noteDuration in listOf(3, 6, 12, 24, 48, 96)
    val dots = if (isDotted) listOf(DotMark(DotSide.RIGHT, "•")) else emptyList()
    return DurationMarkup(
      dots = dots,
      isTremolo = hasTremolo,
      showPauseCircle = note == ShakuhachiNote.REST,
    )
  }
}
