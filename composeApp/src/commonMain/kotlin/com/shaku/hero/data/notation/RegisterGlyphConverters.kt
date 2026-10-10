package com.shaku.hero.data.notation

import com.shaku.hero.data.ShakuhachiRegister

data class RegisterMatch(
  val register: ShakuhachiRegister,
  val length: Int,
)

data class RegisterPattern(
  val pattern: String,
  val register: ShakuhachiRegister,
)

interface RegisterGlyphConverter {
  val glyphSet: RegisterGlyphSet
  val patterns: List<RegisterPattern>

  fun getLabel(register: ShakuhachiRegister): String

  fun getGlyph(register: ShakuhachiRegister): String
}

object RegisterGlyphConverters {
  fun forGlyphSet(glyphSet: RegisterGlyphSet): RegisterGlyphConverter =
    when (glyphSet) {
      RegisterGlyphSet.KANJI -> KanjiRegisterConverter
      RegisterGlyphSet.ROMAJI -> RomajiRegisterConverter
      RegisterGlyphSet.NUMBERS -> NumberRegisterConverter
      RegisterGlyphSet.TOZAN_DOTS -> TozanDotRegisterConverter
      RegisterGlyphSet.CHIKUHO_DOTS -> ChikuhoDotRegisterConverter
      RegisterGlyphSet.MYOAN_DOTS -> MyoanDotRegisterConverter
    }
}

private object KanjiRegisterConverter : RegisterGlyphConverter {
  override val glyphSet: RegisterGlyphSet = RegisterGlyphSet.KANJI

  private val labels: Map<ShakuhachiRegister, String> =
    mapOf(
      ShakuhachiRegister.OTSU to "乙",
      ShakuhachiRegister.KAN to "甲",
      ShakuhachiRegister.DAI_KAN to "大甲",
    )

  override val patterns: List<RegisterPattern> =
    labels.entries
      .map { RegisterPattern(it.value, it.key) }
      .sortedByDescending { it.pattern.length }

  override fun getLabel(register: ShakuhachiRegister): String = labels.getValue(register)

  override fun getGlyph(register: ShakuhachiRegister): String = getLabel(register)
}

private object RomajiRegisterConverter : RegisterGlyphConverter {
  override val glyphSet: RegisterGlyphSet = RegisterGlyphSet.ROMAJI

  private val labels: Map<ShakuhachiRegister, String> =
    mapOf(
      ShakuhachiRegister.OTSU to "Ot",
      ShakuhachiRegister.KAN to "Ka",
      ShakuhachiRegister.DAI_KAN to "DK",
    )

  override val patterns: List<RegisterPattern> =
    labels.entries
      .map { RegisterPattern(it.value, it.key) }
      .sortedByDescending { it.pattern.length }

  override fun getLabel(register: ShakuhachiRegister): String = labels.getValue(register)

  override fun getGlyph(register: ShakuhachiRegister): String = getLabel(register)
}

private object TozanDotRegisterConverter : RegisterGlyphConverter {
  override val glyphSet: RegisterGlyphSet = RegisterGlyphSet.TOZAN_DOTS

  private val labels =
    mapOf(
      ShakuhachiRegister.OTSU to "",
      ShakuhachiRegister.KAN to "•",
      ShakuhachiRegister.DAI_KAN to "••",
    )

  override val patterns: List<RegisterPattern> =
    labels.entries
      .filter { it.value.isNotEmpty() }
      .map { RegisterPattern(it.value, it.key) }
      .sortedByDescending { it.pattern.length }

  override fun getLabel(register: ShakuhachiRegister): String = labels.getValue(register)

  override fun getGlyph(register: ShakuhachiRegister): String = getLabel(register)
}

private object ChikuhoDotRegisterConverter : RegisterGlyphConverter {
  override val glyphSet: RegisterGlyphSet = RegisterGlyphSet.CHIKUHO_DOTS

  private val labels =
    mapOf(
      ShakuhachiRegister.OTSU to "",
      ShakuhachiRegister.KAN to "•",
      ShakuhachiRegister.DAI_KAN to "••",
    )

  override val patterns: List<RegisterPattern> =
    labels.entries
      .filter { it.value.isNotEmpty() }
      .map { RegisterPattern(it.value, it.key) }
      .sortedByDescending { it.pattern.length }

  override fun getLabel(register: ShakuhachiRegister): String = labels.getValue(register)

  override fun getGlyph(register: ShakuhachiRegister): String = getLabel(register)
}

private object MyoanDotRegisterConverter : RegisterGlyphConverter {
  override val glyphSet: RegisterGlyphSet = RegisterGlyphSet.MYOAN_DOTS

  private val labels =
    mapOf(
      ShakuhachiRegister.OTSU to "",
      ShakuhachiRegister.KAN to "•",
      ShakuhachiRegister.DAI_KAN to "••",
    )

  override val patterns: List<RegisterPattern> =
    labels.entries
      .filter { it.value.isNotEmpty() }
      .map { RegisterPattern(it.value, it.key) }
      .sortedByDescending { it.pattern.length }

  override fun getLabel(register: ShakuhachiRegister): String = labels.getValue(register)

  override fun getGlyph(register: ShakuhachiRegister): String = getLabel(register)
}

private object NumberRegisterConverter : RegisterGlyphConverter {
  override val glyphSet: RegisterGlyphSet = RegisterGlyphSet.NUMBERS

  private val labels: Map<ShakuhachiRegister, String> =
    mapOf(
      ShakuhachiRegister.OTSU to "1",
      ShakuhachiRegister.KAN to "2",
      ShakuhachiRegister.DAI_KAN to "3",
    )

  override val patterns: List<RegisterPattern> =
    labels.entries
      .map { RegisterPattern(it.value, it.key) }
      .sortedByDescending { it.pattern.length }

  override fun getLabel(register: ShakuhachiRegister): String = labels.getValue(register)

  override fun getGlyph(register: ShakuhachiRegister): String = getLabel(register)
}
