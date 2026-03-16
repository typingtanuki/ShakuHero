package com.shaku.hero.data.notation

import com.shaku.hero.data.HoleState
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister

/**
 * Data class representing how duration/timing is displayed.
 */
data class DurationMarkup(
  val dots: List<DotMark> = emptyList(),
  val ticks: List<TickMark> = emptyList(),
  val lineCount: Int = 0, // 0: none, 1: single, 2: double
  val isTremolo: Boolean = false,
  val showPauseCircle: Boolean = false,
)

data class DotMark(
  val side: DotSide,
  val symbol: String,
)

enum class DotSide {
  LEFT,
  RIGHT,
}

data class TickMark(
  val type: TickType,
  val yOffsetFraction: Float = 0f,
)

enum class TickType {
  NONE,
  HORIZONTAL,
  VERTICAL,
}

/**
 * Interface for different shakuhachi notation systems.
 */
interface ShakuhachiNotation {
  fun getNoteGlyph(note: ShakuhachiNote): String

  fun getMeriSymbol(note: ShakuhachiNote): String

  /**
   * Returns the full label for the note (e.g. "RoM" or "ロメ")
   */
  fun getNoteLabel(note: ShakuhachiNote): String

  fun getRegisterLabel(register: ShakuhachiRegister): String

  fun getFingering(note: ShakuhachiNote): List<HoleState>

  fun getNoteDurationMarkup(
    noteDuration: Int,
    prevTotalDuration: Int,
    hasTremolo: Boolean = false,
  ): DurationMarkup

  fun getPauseDurationMarkup(
    pauseDuration: Int,
    prevTotalDuration: Int,
  ): DurationMarkup
}
