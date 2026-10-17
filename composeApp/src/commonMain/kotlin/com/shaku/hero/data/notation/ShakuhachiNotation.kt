package com.shaku.hero.data.notation

import com.shaku.hero.data.HoleState
import com.shaku.hero.data.KinkoBeatPoint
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
  val kinkoBeatPoints: List<KinkoBeatPoint> = emptyList(),
  val hasKinkoSourceTiming: Boolean = false,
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

internal fun chikuhoDurationScale(noteDuration: Int): Float = noteDuration.coerceAtLeast(1) / 4f

/**
 * Interface for different shakuhachi notation systems.
 */
class ShakuhachiNotation(
  private val settings: NotationSettings,
) {
  fun cardSize(): CardSize = settings.cardSize

  fun notationFont(): NotationFont = settings.notationFont

  fun notationFontScale(): Float = settings.notationFontScale.coerceIn(0.75f, 1.5f)

  fun registerGlyphSet(): RegisterGlyphSet = settings.registerGlyphSet

  fun noteGlyphSet(): NoteGlyphSet = settings.noteGlyphSet

  fun useDurationCard(): Boolean =
    settings.timingNotation === TimingNotation.KINKO_DOTS || settings.timingNotation === TimingNotation.TOZAN_TICKS

  fun useRepeatGlyph(): Boolean =
    settings.noteGlyphSet === NoteGlyphSet.KINKO_KANA ||
      settings.noteGlyphSet === NoteGlyphSet.KSK_KANA ||
      settings.noteGlyphSet === NoteGlyphSet.KINKO_ROMAJI

  fun getNoteGlyph(note: ShakuhachiNote): String = ShakuhachiNotationDetails.getNoteGlyph(settings.noteGlyphSet, note)

  fun getMeriSymbol(note: ShakuhachiNote): String = ShakuhachiNotationDetails.getMeriSymbol(settings.noteGlyphSet, note)

  fun getNoteLabel(note: ShakuhachiNote): String = ShakuhachiNotationDetails.getNoteLabel(settings.noteGlyphSet, note)

  fun getRegisterLabel(register: ShakuhachiRegister): String =
    ShakuhachiNotationDetails.getRegisterLabel(settings.registerGlyphSet, register)

  fun getFingering(note: ShakuhachiNote): List<HoleState> = ShakuhachiNotationDetails.getFingering(note)

  fun getNoteDurationMarkup(
    note: ShakuhachiNote,
    noteDuration: Int,
    prevTotalDuration: Int,
    hasTremolo: Boolean = false,
  ): DurationMarkup =
    ShakuhachiNotationDetails.getNoteDurationMarkup(
      settings.timingNotation,
      note,
      noteDuration,
      prevTotalDuration,
      hasTremolo,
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
    note: ShakuhachiNote,
    noteDuration: Int,
    prevTotalDuration: Int,
    hasTremolo: Boolean = false,
  ): DurationMarkup {
    if (timingNotation == TimingNotation.NONE) {
      return DurationMarkup()
    }

    val isRest = note == ShakuhachiNote.REST

    if (timingNotation == TimingNotation.KINKO_DOTS) {
      return if (isRest) {
        getKinkoPauseDurationMarkup(noteDuration, prevTotalDuration)
      } else {
        getKinkoNoteDurationMarkup(noteDuration, prevTotalDuration, hasTremolo)
      }
    }
    if (timingNotation == TimingNotation.CHIKUHO_TICKS) {
      return if (isRest) {
        getChikuhoPauseDurationMarkup(noteDuration)
      } else {
        getChikuhoNoteDurationMarkup(noteDuration, hasTremolo)
      }
    }
    if (timingNotation == TimingNotation.TOZAN_TICKS) {
      return if (isRest) {
        getTozanPauseDurationMarkup(noteDuration)
      } else {
        getTozanNoteDurationMarkup(noteDuration, hasTremolo)
      }
    }

    return DurationMarkup()
  }

  private fun getChikuhoNoteDurationMarkup(
    noteDuration: Int,
    hasTremolo: Boolean,
  ): DurationMarkup {
    val branchCount =
      when (noteDuration) {
        2 -> 1
        1 -> 2
        else -> 0
      }

    return DurationMarkup(
      ticks = List(branchCount) { TickMark(TickType.HORIZONTAL) },
      isTremolo = hasTremolo,
    )
  }

  private fun getTozanNoteDurationMarkup(
    noteDuration: Int,
    hasTremolo: Boolean,
  ): DurationMarkup {
    val tickCount =
      when (noteDuration) {
        2 -> 1
        1 -> 2
        else -> 0
      }
    return DurationMarkup(
      ticks = List(tickCount) { TickMark(TickType.HORIZONTAL) },
      isTremolo = hasTremolo,
    )
  }

  private fun getTozanPauseDurationMarkup(restDuration: Int): DurationMarkup {
    val beatCount = (restDuration + 3) / 4
    return DurationMarkup(
      dots = List(beatCount) { DotMark(DotSide.RIGHT, "〇") },
    )
  }

  private fun countModulo(
    start: Int,
    end: Int,
    divisor: Int,
    remainder: Int,
  ): Int = (end - 1 - remainder).floorDiv(divisor) - (start - 1 - remainder).floorDiv(divisor)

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

    // Multiples of 2 which are not multiples of 4
    val leftDots = countModulo(prevTotalDuration, prevTotalDuration + noteDuration, 4, 2)
    // Multiples of 4
    val rightDots = countModulo(prevTotalDuration, prevTotalDuration + noteDuration, 4, 0)

    // Only show right if we have right ones
    val dotCount =
      if (rightDots == 0) {
        leftDots
      } else {
        rightDots
      }
    val dotSide =
      if (rightDots == 0) {
        DotSide.LEFT
      } else {
        DotSide.RIGHT
      }

    val dots = List(dotCount) { DotMark(dotSide, "•") }

    return DurationMarkup(
      dots = dots,
      lineCount = lineCount,
      isTremolo = hasTremolo,
    )
  }

  private fun getKinkoPauseDurationMarkup(
    pauseDuration: Int,
    prevTotalDuration: Int,
  ): DurationMarkup {
    val leftDots = countModulo(prevTotalDuration, prevTotalDuration + pauseDuration, 4, 2)
    val rightDots = countModulo(prevTotalDuration, prevTotalDuration + pauseDuration, 4, 0)
    val dotCount =
      if (rightDots == 0) {
        leftDots
      } else {
        rightDots
      }
    val dotSide =
      if (rightDots == 0) {
        DotSide.LEFT
      } else {
        DotSide.RIGHT
      }

    val dots = List(dotCount) { DotMark(dotSide, "▲") }

    return DurationMarkup(
      dots = dots,
      showPauseCircle = true,
      lineCount = 0,
    )
  }

  private fun getChikuhoPauseDurationMarkup(pauseDuration: Int): DurationMarkup {
    val completeBeats = pauseDuration / 4
    val remainder = pauseDuration % 4
    val branchCount =
      when (remainder) {
        2 -> 1
        1 -> 2
        else -> 0
      }

    return DurationMarkup(
      dots = List(completeBeats) { DotMark(DotSide.RIGHT, "〇") },
      ticks = List(branchCount) { TickMark(TickType.HORIZONTAL) },
    )
  }
}
