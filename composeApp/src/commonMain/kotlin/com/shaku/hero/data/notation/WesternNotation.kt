package com.shaku.hero.data.notation

import com.shaku.hero.data.HoleState
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister

class WesternNotation : ShakuhachiNotation {
  override fun getNoteGlyph(note: ShakuhachiNote): String = note.englishLabel

  override fun getMeriSymbol(note: ShakuhachiNote): String {
    val label = note.englishLabel
    return when {
      label.endsWith("D") -> "D"
      label.endsWith("M") -> "M"
      else -> ""
    }
  }

  override fun getNoteLabel(note: ShakuhachiNote): String = note.englishLabel

  override fun getRegisterLabel(register: ShakuhachiRegister): String = register.englishLabel

  override fun getFingering(note: ShakuhachiNote): List<HoleState> = note.holeStates

  override fun getNoteDurationMarkup(
    noteDuration: Int,
    prevTotalDuration: Int,
    hasTremolo: Boolean,
  ): DurationMarkup {
    // Basic mapping for dots
    val isDotted = noteDuration in listOf(3, 6, 12, 24, 48, 96)
    val dots = if (isDotted) listOf(DotMark(DotSide.RIGHT, "•")) else emptyList()
    return DurationMarkup(
      dots = dots,
      isTremolo = hasTremolo,
    )
  }

  override fun getPauseDurationMarkup(
    pauseDuration: Int,
    prevTotalDuration: Int,
  ): DurationMarkup {
    val isDotted = pauseDuration in listOf(3, 6, 12, 24, 48, 96)
    val dots = if (isDotted) listOf(DotMark(DotSide.RIGHT, "•")) else emptyList()
    return DurationMarkup(
      dots = dots,
    )
  }
}
