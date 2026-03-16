package com.shaku.hero.data.notation

import com.shaku.hero.data.CardStyle
import com.shaku.hero.data.HoleState
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister

class ChikuhoNotation(
  private val cardStyle: CardStyle,
) : ShakuhachiNotation {
  override fun getNoteGlyph(note: ShakuhachiNote): String =
    when (cardStyle) {
      CardStyle.KANA -> {
        when (note) {
          ShakuhachiNote.RO, ShakuhachiNote.RO_M -> "フ"
          ShakuhachiNote.TSU, ShakuhachiNote.TSU_M, ShakuhachiNote.TSU_DM -> "ホ"
          ShakuhachiNote.RE, ShakuhachiNote.RE_M -> "ウ"
          ShakuhachiNote.CHI, ShakuhachiNote.CHI_M -> "エ"
          ShakuhachiNote.RI, ShakuhachiNote.RI_M, ShakuhachiNote.RI_DM -> "ヤ"
          ShakuhachiNote.HI, ShakuhachiNote.HI_M -> "イ"
        }
      }

      CardStyle.ENGLISH -> {
        when (note) {
          ShakuhachiNote.RO, ShakuhachiNote.RO_M -> "Fu"
          ShakuhachiNote.TSU, ShakuhachiNote.TSU_M, ShakuhachiNote.TSU_DM -> "Ho"
          ShakuhachiNote.RE, ShakuhachiNote.RE_M -> "U"
          ShakuhachiNote.CHI, ShakuhachiNote.CHI_M -> "E"
          ShakuhachiNote.RI, ShakuhachiNote.RI_M, ShakuhachiNote.RI_DM -> "Ya"
          ShakuhachiNote.HI, ShakuhachiNote.HI_M -> "I"
        }
      }

      CardStyle.NUMBER -> note.holeCount.toString()
    }

  override fun getMeriSymbol(note: ShakuhachiNote): String =
    when (cardStyle) {
      CardStyle.KANA -> {
        when {
          note.isDaiMeri() -> "大"
          note.isMeri() -> "メ"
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

  override fun getNoteLabel(note: ShakuhachiNote): String {
    if (cardStyle != CardStyle.KANA && cardStyle != CardStyle.ENGLISH) {
      return KinkoNotation(cardStyle).getNoteLabel(note)
    }
    val glyph = getNoteGlyph(note)
    val meri = getMeriSymbol(note)
    return glyph + meri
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
    val horizontalCount = noteDuration / 4
    val verticalCount = (noteDuration % 4) / 2

    return DurationMarkup(
      ticks =
        List(horizontalCount) { TickMark(TickType.HORIZONTAL) } +
          List(verticalCount) {
            TickMark(
              TickType.VERTICAL,
            )
          },
      isTremolo = hasTremolo,
    )
  }

  override fun getPauseDurationMarkup(
    pauseDuration: Int,
    prevTotalDuration: Int,
  ): DurationMarkup {
    val horizontalCount = pauseDuration / 4
    val verticalCount = (pauseDuration % 4) / 2

    return DurationMarkup(
      ticks =
        List(horizontalCount) { TickMark(TickType.HORIZONTAL) } +
          List(verticalCount) {
            TickMark(
              TickType.VERTICAL,
            )
          },
    )
  }
}
