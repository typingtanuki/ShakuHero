package com.shaku.hero.data.notation

import com.shaku.hero.data.NotationPattern
import com.shaku.hero.data.ShakuhachiNote

interface NoteGlyphConverter {
  val glyphSet: NoteGlyphSet
  val patterns: List<NotationPattern>

  fun getLabel(note: ShakuhachiNote): String

  fun getGlyph(note: ShakuhachiNote): String

  fun getMeriSymbol(note: ShakuhachiNote): String
}

object NoteGlyphConverters {
  fun forGlyphSet(glyphSet: NoteGlyphSet): NoteGlyphConverter =
    when (glyphSet) {
      NoteGlyphSet.KINKO_KANA -> KinkoKanaNoteConverter
      NoteGlyphSet.KSK_KANA -> KskKanaNoteConverter
      NoteGlyphSet.FUHOU_KANA -> FuhouKanaNoteConverter
      NoteGlyphSet.TOZAN_KANA -> TozanKanaNoteConverter
      NoteGlyphSet.MYOAN_KANA -> MyoanKanaNoteConverter
      NoteGlyphSet.MYOAN_NUMBERS -> MyoanNumberNoteConverter
      NoteGlyphSet.KINKO_ROMAJI -> KinkoRomajiNoteConverter
      NoteGlyphSet.FUHOU_ROMAJI -> FuhouRomajiNoteConverter
      NoteGlyphSet.NUMBERS -> NumberNoteConverter
      NoteGlyphSet.WESTERN -> WesternNoteConverter
    }
}

private object KinkoKanaNoteConverter : NoteGlyphConverter {
  override val glyphSet: NoteGlyphSet = NoteGlyphSet.KINKO_KANA
  private val labels: Map<ShakuhachiNote, String> =
    mapOf(
      ShakuhachiNote.RO to "ロ",
      ShakuhachiNote.RO_M to "ロメ",
      ShakuhachiNote.TSU to "ツ",
      ShakuhachiNote.TSU_M to "ツメ",
      ShakuhachiNote.TSU_DM to "ツ大メ",
      ShakuhachiNote.RE to "レ",
      ShakuhachiNote.RE_M to "レメ",
      ShakuhachiNote.CHI to "チ",
      ShakuhachiNote.CHI_M to "チメ",
      ShakuhachiNote.RI to "リ",
      ShakuhachiNote.RI_M to "リメ",
      ShakuhachiNote.RI_DM to "リ大メ",
      ShakuhachiNote.HI to "ヒ",
      ShakuhachiNote.HI_M to "ヒメ",
      ShakuhachiNote.REST to "0",
      ShakuhachiNote.PHRASE_END to "/",
    )

  override val patterns: List<NotationPattern> =
    labels.entries
      .map { NotationPattern(it.value, it.key) }
      .sortedByDescending { it.pattern.length }

  override fun getLabel(note: ShakuhachiNote): String = labels.getOrElse(note) { "" }

  override fun getGlyph(note: ShakuhachiNote): String =
    if (note == ShakuhachiNote.PHRASE_END) "/" else getLabel(note).firstOrNull()?.toString() ?: ""

  override fun getMeriSymbol(note: ShakuhachiNote): String =
    when {
      note == ShakuhachiNote.REST || note == ShakuhachiNote.PHRASE_END -> ""
      note.isDaiMeri() -> "大"
      note.isMeri() -> "メ"
      else -> ""
    }
}

private object KskKanaNoteConverter : NoteGlyphConverter {
  override val glyphSet: NoteGlyphSet = NoteGlyphSet.KSK_KANA
  private val labels =
    mapOf(
      ShakuhachiNote.RO to "ロ",
      ShakuhachiNote.RO_M to "ロメ",
      ShakuhachiNote.TSU to "ツ",
      ShakuhachiNote.TSU_M to "ツメ",
      ShakuhachiNote.TSU_DM to "ツ大メ",
      ShakuhachiNote.RE to "レ",
      ShakuhachiNote.RE_M to "レメ",
      ShakuhachiNote.CHI to "チ",
      ShakuhachiNote.CHI_M to "チメ",
      ShakuhachiNote.KSK_U to "ウ",
      ShakuhachiNote.RI to "リ",
      ShakuhachiNote.RI_M to "リメ",
      ShakuhachiNote.RI_DM to "リ大メ",
      ShakuhachiNote.HI to "ヒ",
      ShakuhachiNote.HI_M to "ヒメ",
      ShakuhachiNote.REST to "0",
      ShakuhachiNote.PHRASE_END to "/",
    )

  override val patterns: List<NotationPattern> =
    labels.entries.map { NotationPattern(it.value, it.key) }.sortedByDescending { it.pattern.length }

  override fun getLabel(note: ShakuhachiNote): String = labels.getOrElse(note) { "" }

  override fun getGlyph(note: ShakuhachiNote): String =
    if (note ==
      ShakuhachiNote.PHRASE_END
    ) {
      "/"
    } else {
      getLabel(note).firstOrNull()?.toString() ?: ""
    }

  override fun getMeriSymbol(note: ShakuhachiNote): String =
    when {
      note == ShakuhachiNote.REST || note == ShakuhachiNote.PHRASE_END -> ""
      note.isDaiMeri() -> "大"
      note.isMeri() -> "メ"
      else -> ""
    }
}

private object FuhouKanaNoteConverter : NoteGlyphConverter {
  override val glyphSet: NoteGlyphSet = NoteGlyphSet.FUHOU_KANA
  private val labels: Map<ShakuhachiNote, String> =
    mapOf(
      ShakuhachiNote.RO to "ふ",
      ShakuhachiNote.RO_M to "ふメ",
      ShakuhachiNote.TSU to "ほ",
      ShakuhachiNote.TSU_M to "ほメ",
      ShakuhachiNote.TSU_DM to "ほ大メ",
      ShakuhachiNote.RE to "う",
      ShakuhachiNote.RE_M to "うメ",
      ShakuhachiNote.CHI to "は",
      ShakuhachiNote.CHI_M to "はメ",
      ShakuhachiNote.RI to "り",
      ShakuhachiNote.RI_M to "りメ",
      ShakuhachiNote.RI_DM to "り大メ",
      ShakuhachiNote.HI to "い",
      ShakuhachiNote.HI_M to "いメ",
      ShakuhachiNote.REST to "0",
      ShakuhachiNote.PHRASE_END to "/",
    )

  override val patterns: List<NotationPattern> =
    labels.entries
      .map { NotationPattern(it.value, it.key) }
      .sortedByDescending { it.pattern.length }

  override fun getLabel(note: ShakuhachiNote): String = labels.getOrElse(note) { "" }

  override fun getGlyph(note: ShakuhachiNote): String =
    if (note == ShakuhachiNote.PHRASE_END) "/" else getLabel(note).firstOrNull()?.toString() ?: ""

  override fun getMeriSymbol(note: ShakuhachiNote): String =
    when {
      note == ShakuhachiNote.REST || note == ShakuhachiNote.PHRASE_END -> ""
      note.isDaiMeri() -> "大"
      note.isMeri() -> "メ"
      else -> ""
    }
}

private object TozanKanaNoteConverter : NoteGlyphConverter {
  override val glyphSet: NoteGlyphSet = NoteGlyphSet.TOZAN_KANA
  private val labels =
    mapOf(
      ShakuhachiNote.RO to "ロ",
      ShakuhachiNote.RO_M to "ロメ",
      ShakuhachiNote.TSU to "ツ",
      ShakuhachiNote.TSU_M to "ツメ",
      ShakuhachiNote.TSU_DM to "ツ大メ",
      ShakuhachiNote.RE to "レ",
      ShakuhachiNote.RE_M to "レメ",
      ShakuhachiNote.CHI to "チ",
      ShakuhachiNote.CHI_M to "チメ",
      ShakuhachiNote.KSK_U to "ウ",
      ShakuhachiNote.RI to "ハ",
      ShakuhachiNote.RI_M to "ハメ",
      ShakuhachiNote.RI_DM to "ハ大メ",
      ShakuhachiNote.HI to "ヒ",
      ShakuhachiNote.HI_M to "ヒメ",
      ShakuhachiNote.REST to "0",
      ShakuhachiNote.PHRASE_END to "/",
    )
  override val patterns: List<NotationPattern> =
    labels.entries
      .map { NotationPattern(it.value, it.key) }
      .sortedByDescending { it.pattern.length }

  override fun getLabel(note: ShakuhachiNote): String = labels.getOrElse(note) { "" }

  override fun getGlyph(note: ShakuhachiNote): String =
    if (note == ShakuhachiNote.PHRASE_END) "/" else getLabel(note).firstOrNull()?.toString() ?: ""

  override fun getMeriSymbol(note: ShakuhachiNote): String =
    when {
      note == ShakuhachiNote.REST || note == ShakuhachiNote.PHRASE_END -> ""
      note.isDaiMeri() -> "大"
      note.isMeri() -> "メ"
      else -> ""
    }
}

private object MyoanKanaNoteConverter : NoteGlyphConverter {
  override val glyphSet: NoteGlyphSet = NoteGlyphSet.MYOAN_KANA
  private val labels: Map<ShakuhachiNote, String> =
    mapOf(
      ShakuhachiNote.RO to "フ",
      ShakuhachiNote.RO_M to "フメ",
      ShakuhachiNote.TSU to "ホ",
      ShakuhachiNote.TSU_M to "ホメ",
      ShakuhachiNote.TSU_DM to "ホ大メ",
      ShakuhachiNote.RE to "ウ",
      ShakuhachiNote.RE_M to "ウメ",
      ShakuhachiNote.CHI to "ハ",
      ShakuhachiNote.CHI_M to "ハメ",
      ShakuhachiNote.RI to "リ",
      ShakuhachiNote.RI_M to "リメ",
      ShakuhachiNote.RI_DM to "リ大メ",
      ShakuhachiNote.HI to "ヒ",
      ShakuhachiNote.HI_M to "ヒメ",
      ShakuhachiNote.REST to "〇",
      ShakuhachiNote.PHRASE_END to "〇",
    )

  override val patterns: List<NotationPattern> =
    labels.entries
      .filter { it.key != ShakuhachiNote.PHRASE_END }
      .map { NotationPattern(it.value, it.key) }
      .sortedByDescending { it.pattern.length }

  override fun getLabel(note: ShakuhachiNote): String = labels.getOrElse(note) { "" }

  override fun getGlyph(note: ShakuhachiNote): String =
    when (note) {
      ShakuhachiNote.REST, ShakuhachiNote.PHRASE_END -> "〇"
      else -> getLabel(note).firstOrNull()?.toString() ?: ""
    }

  override fun getMeriSymbol(note: ShakuhachiNote): String =
    when {
      note == ShakuhachiNote.REST || note == ShakuhachiNote.PHRASE_END -> ""
      note.isDaiMeri() -> "大"
      note.isMeri() -> "メ"
      else -> ""
    }
}

private object MyoanNumberNoteConverter : NoteGlyphConverter {
  override val glyphSet: NoteGlyphSet = NoteGlyphSet.MYOAN_NUMBERS
  private val labels =
    mapOf(
      ShakuhachiNote.RO to "一",
      ShakuhachiNote.RO_M to "一メ",
      ShakuhachiNote.TSU to "二",
      ShakuhachiNote.TSU_M to "二メ",
      ShakuhachiNote.TSU_DM to "二大メ",
      ShakuhachiNote.RE to "三",
      ShakuhachiNote.RE_M to "三メ",
      ShakuhachiNote.CHI to "四",
      ShakuhachiNote.CHI_M to "四メ",
      ShakuhachiNote.RI to "五",
      ShakuhachiNote.RI_M to "五メ",
      ShakuhachiNote.RI_DM to "五大メ",
      ShakuhachiNote.HI to "ヒ",
      ShakuhachiNote.HI_M to "ヒメ",
      ShakuhachiNote.REST to "〇",
      ShakuhachiNote.PHRASE_END to "〇",
    )

  override val patterns: List<NotationPattern> =
    labels.entries
      .filter { it.key != ShakuhachiNote.PHRASE_END }
      .map { NotationPattern(it.value, it.key) }
      .sortedByDescending { it.pattern.length }

  override fun getLabel(note: ShakuhachiNote): String = labels.getValue(note)

  override fun getGlyph(note: ShakuhachiNote): String =
    when (note) {
      ShakuhachiNote.REST, ShakuhachiNote.PHRASE_END -> "〇"
      else -> labels.getValue(note).firstOrNull()?.toString() ?: ""
    }

  override fun getMeriSymbol(note: ShakuhachiNote): String =
    when {
      note == ShakuhachiNote.REST || note == ShakuhachiNote.PHRASE_END -> ""
      note.isDaiMeri() -> "大"
      note.isMeri() -> "メ"
      else -> ""
    }
}

private object KinkoRomajiNoteConverter : NoteGlyphConverter {
  override val glyphSet: NoteGlyphSet = NoteGlyphSet.KINKO_ROMAJI
  private val labels: Map<ShakuhachiNote, String> =
    mapOf(
      ShakuhachiNote.RO to "Ro",
      ShakuhachiNote.RO_M to "RoM",
      ShakuhachiNote.TSU to "Ts",
      ShakuhachiNote.TSU_M to "TsM",
      ShakuhachiNote.TSU_DM to "TsD",
      ShakuhachiNote.RE to "Re",
      ShakuhachiNote.RE_M to "ReM",
      ShakuhachiNote.CHI to "Ch",
      ShakuhachiNote.CHI_M to "ChM",
      ShakuhachiNote.RI to "Ri",
      ShakuhachiNote.RI_M to "RiM",
      ShakuhachiNote.RI_DM to "RiD",
      ShakuhachiNote.HI to "Hi",
      ShakuhachiNote.HI_M to "HiM",
      ShakuhachiNote.REST to "0",
      ShakuhachiNote.PHRASE_END to "/",
    )

  override val patterns: List<NotationPattern> =
    labels.entries
      .map { NotationPattern(it.value, it.key) }
      .sortedByDescending { it.pattern.length }

  override fun getLabel(note: ShakuhachiNote): String = labels.getOrElse(note) { "" }

  override fun getGlyph(note: ShakuhachiNote): String = if (note == ShakuhachiNote.PHRASE_END) "/" else getLabel(note).take(2)

  override fun getMeriSymbol(note: ShakuhachiNote): String =
    when {
      note == ShakuhachiNote.REST || note == ShakuhachiNote.PHRASE_END -> ""
      note.isDaiMeri() -> "D"
      note.isMeri() -> "M"
      else -> ""
    }
}

private object FuhouRomajiNoteConverter : NoteGlyphConverter {
  override val glyphSet: NoteGlyphSet = NoteGlyphSet.FUHOU_ROMAJI
  private val labels: Map<ShakuhachiNote, String> =
    mapOf(
      ShakuhachiNote.RO to "Fu",
      ShakuhachiNote.RO_M to "FuM",
      ShakuhachiNote.TSU to "Ho",
      ShakuhachiNote.TSU_M to "HoM",
      ShakuhachiNote.TSU_DM to "HoD",
      ShakuhachiNote.RE to "U",
      ShakuhachiNote.RE_M to "UM",
      ShakuhachiNote.CHI to "E",
      ShakuhachiNote.CHI_M to "EM",
      ShakuhachiNote.RI to "Ya",
      ShakuhachiNote.RI_M to "YaM",
      ShakuhachiNote.RI_DM to "YaD",
      ShakuhachiNote.HI to "I",
      ShakuhachiNote.HI_M to "IM",
      ShakuhachiNote.REST to "0",
      ShakuhachiNote.PHRASE_END to "/",
    )

  override val patterns: List<NotationPattern> =
    labels.entries
      .map { NotationPattern(it.value, it.key) }
      .sortedByDescending { it.pattern.length }

  override fun getLabel(note: ShakuhachiNote): String = labels.getOrElse(note) { "" }

  override fun getGlyph(note: ShakuhachiNote): String = if (note == ShakuhachiNote.PHRASE_END) "/" else getLabel(note).take(2)

  override fun getMeriSymbol(note: ShakuhachiNote): String =
    when {
      note == ShakuhachiNote.REST || note == ShakuhachiNote.PHRASE_END -> ""
      note.isDaiMeri() -> "D"
      note.isMeri() -> "M"
      else -> ""
    }
}

private object NumberNoteConverter : NoteGlyphConverter {
  override val glyphSet: NoteGlyphSet = NoteGlyphSet.NUMBERS

  override val patterns: List<NotationPattern> =
    ShakuhachiNote.allNotes
      .filter { it != ShakuhachiNote.KSK_U }
      .map { note -> NotationPattern(getLabel(note), note) }
      .sortedByDescending { it.pattern.length }

  override fun getLabel(note: ShakuhachiNote): String = if (note == ShakuhachiNote.KSK_U) "" else numberLabel(note)

  override fun getGlyph(note: ShakuhachiNote): String =
    when (note) {
      ShakuhachiNote.KSK_U -> ""
      ShakuhachiNote.REST -> "0"
      ShakuhachiNote.PHRASE_END -> "/"
      else -> note.holeCount.toString()
    }

  override fun getMeriSymbol(note: ShakuhachiNote): String =
    when {
      note == ShakuhachiNote.REST || note == ShakuhachiNote.PHRASE_END -> ""
      note.isDaiMeri() -> "d"
      note.isMeri() -> "m"
      else -> ""
    }
}

private object WesternNoteConverter : NoteGlyphConverter {
  override val glyphSet: NoteGlyphSet = NoteGlyphSet.WESTERN

  override val patterns: List<NotationPattern> =
    ShakuhachiNote.allNotes
      .filter { it != ShakuhachiNote.KSK_U }
      .map { note -> NotationPattern(getLabel(note), note) }
      .sortedByDescending { it.pattern.length }

  override fun getLabel(note: ShakuhachiNote): String = if (note == ShakuhachiNote.KSK_U) "" else numberLabel(note)

  override fun getGlyph(note: ShakuhachiNote): String =
    when (note) {
      ShakuhachiNote.KSK_U -> ""
      ShakuhachiNote.REST -> "0"
      ShakuhachiNote.PHRASE_END -> "/"
      else -> note.holeCount.toString()
    }

  override fun getMeriSymbol(note: ShakuhachiNote): String =
    when {
      note == ShakuhachiNote.REST || note == ShakuhachiNote.PHRASE_END -> ""
      note.isDaiMeri() -> "d"
      note.isMeri() -> "m"
      else -> ""
    }
}

private fun numberLabel(note: ShakuhachiNote): String {
  if (note == ShakuhachiNote.REST) return "0"
  if (note == ShakuhachiNote.PHRASE_END) return "/"
  val base = note.holeCount.toString()
  val suffix =
    when {
      note.isDaiMeri() -> "d"
      note.isMeri() -> "m"
      else -> ""
    }
  return base + suffix
}
