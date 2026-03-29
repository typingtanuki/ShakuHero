package com.shaku.hero.data.notation

import com.shaku.hero.data.NotationPattern
import com.shaku.hero.data.ShakuhachiNote

object ShakuhachiNoteNotationConverter {
  data class NoteMatch(
    val note: ShakuhachiNote,
    val length: Int,
  )

  fun getLabel(
    note: ShakuhachiNote,
    glyphSet: NoteGlyphSet,
  ): String = NoteGlyphConverters.forGlyphSet(glyphSet).getLabel(note)

  fun getNoteGlyph(
    note: ShakuhachiNote,
    glyphSet: NoteGlyphSet,
  ): String = NoteGlyphConverters.forGlyphSet(glyphSet).getGlyph(note)

  fun getMeriSymbol(
    note: ShakuhachiNote,
    glyphSet: NoteGlyphSet,
  ): String = NoteGlyphConverters.forGlyphSet(glyphSet).getMeriSymbol(note)

  fun parseLabel(
    label: String,
    glyphSet: NoteGlyphSet,
  ): ShakuhachiNote? {
    val trimmed = label.trim()
    if (trimmed.isEmpty()) return null
    return getPatterns(glyphSet).firstOrNull { it.pattern == trimmed }?.note
  }

  fun matchAt(
    input: String,
    startIndex: Int,
    glyphSet: NoteGlyphSet,
  ): NoteMatch? {
    if (startIndex < 0 || startIndex >= input.length) return null
    for (pattern in getPatterns(glyphSet)) {
      if (input.startsWith(pattern.pattern, startIndex)) {
        return NoteMatch(pattern.note, pattern.pattern.length)
      }
    }
    return null
  }

  fun getPatterns(glyphSet: NoteGlyphSet): List<NotationPattern> = NoteGlyphConverters.forGlyphSet(glyphSet).patterns

  private val kinkoKanaPatterns: List<NotationPattern> =
    listOf(
      NotationPattern("リ大メ", ShakuhachiNote.RI_DM),
      NotationPattern("ツ大メ", ShakuhachiNote.TSU_DM),
      NotationPattern("リメ", ShakuhachiNote.RI_M),
      NotationPattern("ロメ", ShakuhachiNote.RO_M),
      NotationPattern("ツメ", ShakuhachiNote.TSU_M),
      NotationPattern("レメ", ShakuhachiNote.RE_M),
      NotationPattern("チメ", ShakuhachiNote.CHI_M),
      NotationPattern("ヒメ", ShakuhachiNote.HI_M),
      NotationPattern("ロ", ShakuhachiNote.RO),
      NotationPattern("ツ", ShakuhachiNote.TSU),
      NotationPattern("レ", ShakuhachiNote.RE),
      NotationPattern("チ", ShakuhachiNote.CHI),
      NotationPattern("リ", ShakuhachiNote.RI),
      NotationPattern("ヒ", ShakuhachiNote.HI),
      NotationPattern("0", ShakuhachiNote.REST),
      NotationPattern("/", ShakuhachiNote.PHRASE_END),
    ).sortedByDescending { it.pattern.length }

  private val fuhouKanaPatterns: List<NotationPattern> =
    listOf(
      NotationPattern("ヤ大メ", ShakuhachiNote.RI_DM),
      NotationPattern("ホ大メ", ShakuhachiNote.TSU_DM),
      NotationPattern("ヤメ", ShakuhachiNote.RI_M),
      NotationPattern("フメ", ShakuhachiNote.RO_M),
      NotationPattern("ホメ", ShakuhachiNote.TSU_M),
      NotationPattern("ウメ", ShakuhachiNote.RE_M),
      NotationPattern("エメ", ShakuhachiNote.CHI_M),
      NotationPattern("イメ", ShakuhachiNote.HI_M),
      NotationPattern("フ", ShakuhachiNote.RO),
      NotationPattern("ホ", ShakuhachiNote.TSU),
      NotationPattern("ウ", ShakuhachiNote.RE),
      NotationPattern("エ", ShakuhachiNote.CHI),
      NotationPattern("ヤ", ShakuhachiNote.RI),
      NotationPattern("イ", ShakuhachiNote.HI),
      NotationPattern("0", ShakuhachiNote.REST),
      NotationPattern("/", ShakuhachiNote.PHRASE_END),
    ).sortedByDescending { it.pattern.length }

  private val kinkoRomajiPatterns: List<NotationPattern> =
    listOf(
      NotationPattern("RiD", ShakuhachiNote.RI_DM),
      NotationPattern("TsD", ShakuhachiNote.TSU_DM),
      NotationPattern("RiM", ShakuhachiNote.RI_M),
      NotationPattern("RoM", ShakuhachiNote.RO_M),
      NotationPattern("TsM", ShakuhachiNote.TSU_M),
      NotationPattern("ReM", ShakuhachiNote.RE_M),
      NotationPattern("ChM", ShakuhachiNote.CHI_M),
      NotationPattern("HiM", ShakuhachiNote.HI_M),
      NotationPattern("Ro", ShakuhachiNote.RO),
      NotationPattern("Ts", ShakuhachiNote.TSU),
      NotationPattern("Re", ShakuhachiNote.RE),
      NotationPattern("Ch", ShakuhachiNote.CHI),
      NotationPattern("Ri", ShakuhachiNote.RI),
      NotationPattern("Hi", ShakuhachiNote.HI),
      NotationPattern("0", ShakuhachiNote.REST),
      NotationPattern("/", ShakuhachiNote.PHRASE_END),
    ).sortedByDescending { it.pattern.length }

  private val fuhouRomajiPatterns: List<NotationPattern> =
    listOf(
      NotationPattern("YaD", ShakuhachiNote.RI_DM),
      NotationPattern("HoD", ShakuhachiNote.TSU_DM),
      NotationPattern("YaM", ShakuhachiNote.RI_M),
      NotationPattern("FuM", ShakuhachiNote.RO_M),
      NotationPattern("HoM", ShakuhachiNote.TSU_M),
      NotationPattern("UM", ShakuhachiNote.RE_M),
      NotationPattern("EM", ShakuhachiNote.CHI_M),
      NotationPattern("IM", ShakuhachiNote.HI_M),
      NotationPattern("Fu", ShakuhachiNote.RO),
      NotationPattern("Ho", ShakuhachiNote.TSU),
      NotationPattern("U", ShakuhachiNote.RE),
      NotationPattern("E", ShakuhachiNote.CHI),
      NotationPattern("Ya", ShakuhachiNote.RI),
      NotationPattern("I", ShakuhachiNote.HI),
      NotationPattern("0", ShakuhachiNote.REST),
      NotationPattern("/", ShakuhachiNote.PHRASE_END),
    ).sortedByDescending { it.pattern.length }

  private val numberPatterns: List<NotationPattern> = buildNumberPatterns()

  private fun buildNumberPatterns(): List<NotationPattern> =
    ShakuhachiNote.allNotes
      .map { note ->
        NotationPattern(labelFor(note, NoteGlyphSet.NUMBERS), note)
      }.sortedByDescending { it.pattern.length }

  private fun labelFor(
    note: ShakuhachiNote,
    glyphSet: NoteGlyphSet,
  ): String =
    when (glyphSet) {
      NoteGlyphSet.KINKO_KANA ->
        when (note) {
          ShakuhachiNote.RO -> "ロ"
          ShakuhachiNote.RO_M -> "ロメ"
          ShakuhachiNote.TSU -> "ツ"
          ShakuhachiNote.TSU_M -> "ツメ"
          ShakuhachiNote.TSU_DM -> "ツ大メ"
          ShakuhachiNote.RE -> "レ"
          ShakuhachiNote.RE_M -> "レメ"
          ShakuhachiNote.CHI -> "チ"
          ShakuhachiNote.CHI_M -> "チメ"
          ShakuhachiNote.RI -> "リ"
          ShakuhachiNote.RI_M -> "リメ"
          ShakuhachiNote.RI_DM -> "リ大メ"
          ShakuhachiNote.HI -> "ヒ"
          ShakuhachiNote.HI_M -> "ヒメ"
          ShakuhachiNote.REST -> "0"
          ShakuhachiNote.PHRASE_END -> "/"
        }

      NoteGlyphSet.FUHOU_KANA ->
        when (note) {
          ShakuhachiNote.RO -> "フ"
          ShakuhachiNote.RO_M -> "フメ"
          ShakuhachiNote.TSU -> "ホ"
          ShakuhachiNote.TSU_M -> "ホメ"
          ShakuhachiNote.TSU_DM -> "ホ大メ"
          ShakuhachiNote.RE -> "ウ"
          ShakuhachiNote.RE_M -> "ウメ"
          ShakuhachiNote.CHI -> "エ"
          ShakuhachiNote.CHI_M -> "エメ"
          ShakuhachiNote.RI -> "ヤ"
          ShakuhachiNote.RI_M -> "ヤメ"
          ShakuhachiNote.RI_DM -> "ヤ大メ"
          ShakuhachiNote.HI -> "イ"
          ShakuhachiNote.HI_M -> "イメ"
          ShakuhachiNote.REST -> "0"
          ShakuhachiNote.PHRASE_END -> "/"
        }

      NoteGlyphSet.KINKO_ROMAJI ->
        when (note) {
          ShakuhachiNote.RO -> "Ro"
          ShakuhachiNote.RO_M -> "RoM"
          ShakuhachiNote.TSU -> "Ts"
          ShakuhachiNote.TSU_M -> "TsM"
          ShakuhachiNote.TSU_DM -> "TsD"
          ShakuhachiNote.RE -> "Re"
          ShakuhachiNote.RE_M -> "ReM"
          ShakuhachiNote.CHI -> "Ch"
          ShakuhachiNote.CHI_M -> "ChM"
          ShakuhachiNote.RI -> "Ri"
          ShakuhachiNote.RI_M -> "RiM"
          ShakuhachiNote.RI_DM -> "RiD"
          ShakuhachiNote.HI -> "Hi"
          ShakuhachiNote.HI_M -> "HiM"
          ShakuhachiNote.REST -> "0"
          ShakuhachiNote.PHRASE_END -> "/"
        }

      NoteGlyphSet.FUHOU_ROMAJI ->
        when (note) {
          ShakuhachiNote.RO -> "Fu"
          ShakuhachiNote.RO_M -> "FuM"
          ShakuhachiNote.TSU -> "Ho"
          ShakuhachiNote.TSU_M -> "HoM"
          ShakuhachiNote.TSU_DM -> "HoD"
          ShakuhachiNote.RE -> "U"
          ShakuhachiNote.RE_M -> "UM"
          ShakuhachiNote.CHI -> "E"
          ShakuhachiNote.CHI_M -> "EM"
          ShakuhachiNote.RI -> "Ya"
          ShakuhachiNote.RI_M -> "YaM"
          ShakuhachiNote.RI_DM -> "YaD"
          ShakuhachiNote.HI -> "I"
          ShakuhachiNote.HI_M -> "IM"
          ShakuhachiNote.REST -> "0"
          ShakuhachiNote.PHRASE_END -> "/"
        }

      NoteGlyphSet.NUMBERS, NoteGlyphSet.WESTERN -> {
        if (note == ShakuhachiNote.REST) {
          "0"
        } else if (note == ShakuhachiNote.PHRASE_END) {
          "/"
        } else {
          val base = note.holeCount.toString()
          val suffix =
            when (note) {
              ShakuhachiNote.RO_M, ShakuhachiNote.TSU_M,
              ShakuhachiNote.RE_M, ShakuhachiNote.CHI_M,
              ShakuhachiNote.RI_M, ShakuhachiNote.HI_M,
              -> "m"

              ShakuhachiNote.TSU_DM, ShakuhachiNote.RI_DM -> "d"
              else -> ""
            }
          base + suffix
        }
      }
    }
}
