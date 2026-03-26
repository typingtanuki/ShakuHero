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
)

enum class TickType {
  HORIZONTAL,
  VERTICAL,
}

/**
 * Interface for different shakuhachi notation systems.
 */
class ShakuhachiNotation(
  private val settings: NotationSettings,
) {
  fun cardSize(): CardSize = settings.cardSize

  fun useDurationCard(): Boolean = settings.timingNotation === TimingNotation.KINKO_DOTS

  fun useRepeatGlyph(): Boolean =
    settings.noteGlyphSet === NoteGlyphSet.KINKO_KANA || settings.noteGlyphSet === NoteGlyphSet.KINKO_ROMAJI

  fun getNoteGlyph(note: ShakuhachiNote): String = ShakuhachiNotationDetails.getNoteGlyph(settings.noteGlyphSet, note)

  fun getMeriSymbol(note: ShakuhachiNote): String = ShakuhachiNotationDetails.getMeriSymbol(settings.noteGlyphSet, note)

  fun getNoteLabel(note: ShakuhachiNote): String = ShakuhachiNotationDetails.getNoteLabel(settings.noteGlyphSet, note)

  fun getRegisterLabel(register: ShakuhachiRegister): String =
    ShakuhachiNotationDetails.getRegisterLabel(settings.registerGlyphSet, register)

  fun getFingering(note: ShakuhachiNote): List<HoleState> = ShakuhachiNotationDetails.getFingering(note)

  fun getNoteDurationMarkup(
    noteDuration: Int,
    prevTotalDuration: Int,
    hasTremolo: Boolean = false,
  ): DurationMarkup =
    ShakuhachiNotationDetails.getNoteDurationMarkup(
      settings.timingNotation,
      noteDuration,
      prevTotalDuration,
      hasTremolo,
    )

  fun getPauseDurationMarkup(
    pauseDuration: Int,
    prevTotalDuration: Int,
  ): DurationMarkup =
    ShakuhachiNotationDetails.getPauseDurationMarkup(
      settings.timingNotation,
      pauseDuration,
      prevTotalDuration,
    )
}

private object ShakuhachiNotationDetails {
  fun getNoteGlyph(
    glyph: NoteGlyphSet,
    note: ShakuhachiNote,
  ): String = ShakuhachiNoteNotationConverter.getNoteGlyph(note, glyph)

  fun getMeriSymbol(
    glyph: NoteGlyphSet,
    note: ShakuhachiNote,
  ): String = ShakuhachiNoteNotationConverter.getMeriSymbol(note, glyph)

  fun getNoteLabel(
    glyph: NoteGlyphSet,
    note: ShakuhachiNote,
  ): String = ShakuhachiNoteNotationConverter.getLabel(note, glyph)

  fun getRegisterLabel(
    glyph: RegisterGlyphSet,
    register: ShakuhachiRegister,
  ): String = ShakuhachiRegisterNotationConverter.getLabel(register, glyph)

  fun getFingering(note: ShakuhachiNote): List<HoleState> = note.holeStates

  fun getNoteDurationMarkup(
    timingNotation: TimingNotation,
    noteDuration: Int,
    prevTotalDuration: Int,
    hasTremolo: Boolean = false,
  ): DurationMarkup {
    if (timingNotation == TimingNotation.NONE) {
      return DurationMarkup()
    }

    if (timingNotation == TimingNotation.KINKO_DOTS) {
      return getKinkoNoteDurationMarkup(noteDuration, prevTotalDuration, hasTremolo)
    }
    if (timingNotation == TimingNotation.CHIKUHO_TICKS) {
      return getChikuhoNoteDurationMarkup(noteDuration, hasTremolo)
    }

    return DurationMarkup()
  }

  private fun getChikuhoNoteDurationMarkup(
    noteDuration: Int,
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

  private fun getKinkoNoteDurationMarkup(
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

  fun getPauseDurationMarkup(
    timingNotation: TimingNotation,
    pauseDuration: Int,
    prevTotalDuration: Int,
  ): DurationMarkup {
    if (timingNotation == TimingNotation.KINKO_DOTS) {
      return getKinkoPauseDurationMarkup(pauseDuration, prevTotalDuration)
    }
    if (timingNotation == TimingNotation.CHIKUHO_TICKS) {
      return getChikuhoPauseDurationMarkup(pauseDuration)
    }
    return DurationMarkup()
  }

  fun getKinkoPauseDurationMarkup(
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

  fun getChikuhoPauseDurationMarkup(pauseDuration: Int): DurationMarkup {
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
      showPauseCircle = true,
    )
  }
}
