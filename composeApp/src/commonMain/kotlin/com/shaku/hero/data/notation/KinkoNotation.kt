package com.shaku.hero.data.notation

import com.shaku.hero.data.CardStyle
import com.shaku.hero.data.HoleState
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister

class KinkoNotation(
  private val cardStyle: CardStyle,
) : ShakuhachiNotation {
  override fun getNoteGlyph(note: ShakuhachiNote): String =
    when (cardStyle) {
      CardStyle.KANA -> note.label.firstOrNull()?.toString() ?: ""
      CardStyle.ENGLISH -> note.englishLabel.take(2)
      CardStyle.NUMBER -> note.holeCount.toString()
    }

  override fun getMeriSymbol(note: ShakuhachiNote): String =
    when (cardStyle) {
      CardStyle.KANA -> {
        val label = note.label
        when {
          label.contains("大メ") -> "大"
          label.contains("メ") -> "メ"
          else -> ""
        }
      }
      CardStyle.ENGLISH -> {
        val label = note.englishLabel
        when {
          label.endsWith("D") -> "D"
          label.endsWith("M") -> "M"
          else -> ""
        }
      }
      CardStyle.NUMBER -> {
        when {
          note.isDaiMeri() -> "d"
          note.isMeri() -> "m"
          else -> ""
        }
      }
    }

  override fun getNoteLabel(note: ShakuhachiNote): String =
    when (cardStyle) {
      CardStyle.KANA -> note.label
      CardStyle.ENGLISH -> note.englishLabel
      CardStyle.NUMBER -> {
        val base = note.holeCount.toString()
        val suffix =
          when {
            note.isDaiMeri() -> "d"
            note.isMeri() -> "m"
            else -> ""
          }
        base + suffix
      }
    }

  override fun getRegisterLabel(register: ShakuhachiRegister): String =
    when (cardStyle) {
      CardStyle.KANA -> register.label
      else -> register.englishLabel
    }

  override fun getFingering(note: ShakuhachiNote): List<HoleState> = note.holeStates

  override fun getNoteDurationMarkup(
    noteDuration: Int,
    prevTotalDuration: Int,
    hasTremolo: Boolean,
  ): DurationMarkup {
    val lineCount =
      when (noteDuration) {
        1 -> 2
        2 -> 1
        else -> 0
      }
    val dotCount = (noteDuration / 4).coerceAtLeast(0)
    val dotSide = if ((prevTotalDuration / 4) % 2 == 0) DotSide.RIGHT else DotSide.LEFT

    val dots = List(dotCount) { DotMark(dotSide, "•") }

    return DurationMarkup(
      dots = dots,
      lineCount = lineCount,
      isTremolo = hasTremolo,
    )
  }

  override fun getPauseDurationMarkup(
    pauseDuration: Int,
    prevTotalDuration: Int,
  ): DurationMarkup {
    val dotCount = if (pauseDuration >= 4) pauseDuration / 4 else 0
    val dotSide = if ((prevTotalDuration / 4) % 2 == 0) DotSide.RIGHT else DotSide.LEFT
    val dots = List(dotCount) { DotMark(dotSide, "▲") }

    return DurationMarkup(
      dots = dots,
      showPauseCircle = true,
      lineCount = 0,
    )
  }
}
