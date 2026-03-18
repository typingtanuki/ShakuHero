package com.shaku.hero.data.notation

import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister

object NotationDisplayUtils {
  fun getNoteGlyph(
    note: ShakuhachiNote,
    glyphSet: NoteGlyphSet,
  ): String =
    when (glyphSet) {
      NoteGlyphSet.KINKO_KANA -> note.label
      NoteGlyphSet.FUHOU_KANA -> note.fuhouLabel
      NoteGlyphSet.KINKO_ROMAJI -> note.englishLabel
      NoteGlyphSet.FUHOU_ROMAJI -> note.fuhouEnglishLabel
      NoteGlyphSet.NUMBERS, NoteGlyphSet.WESTERN -> {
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

  fun getRegisterGlyph(
    register: ShakuhachiRegister,
    glyphSet: RegisterGlyphSet,
  ): String =
    when (glyphSet) {
      RegisterGlyphSet.KANJI -> register.label
      RegisterGlyphSet.ROMAJI -> register.englishLabel
      RegisterGlyphSet.NUMBERS -> register.numericLabel
    }

  fun getMeriSymbol(
    note: ShakuhachiNote,
    glyphSet: NoteGlyphSet,
  ): String =
    when (glyphSet) {
      NoteGlyphSet.KINKO_KANA -> {
        when {
          note.isDaiMeri() -> "大"
          note.isMeri() -> "メ"
          else -> ""
        }
      }

      NoteGlyphSet.FUHOU_KANA -> {
        when {
          note.isDaiMeri() -> "大"
          note.isMeri() -> "メ"
          else -> ""
        }
      }

      NoteGlyphSet.KINKO_ROMAJI, NoteGlyphSet.FUHOU_ROMAJI -> {
        val label =
          if (glyphSet == NoteGlyphSet.KINKO_ROMAJI) note.englishLabel else note.fuhouEnglishLabel
        when {
          label.endsWith("D") -> "D"
          label.endsWith("M") -> "M"
          else -> ""
        }
      }

      NoteGlyphSet.NUMBERS, NoteGlyphSet.WESTERN -> {
        // Numbers usually embed the meri indication in the main glyph (e.g. "1m"),
        // so this might return empty or specific symbols depending on design.
        // For now keeping consistent with previous implementation:
        when {
          note.isDaiMeri() -> "d"
          note.isMeri() -> "m"
          else -> ""
        }
      }
    }
}
