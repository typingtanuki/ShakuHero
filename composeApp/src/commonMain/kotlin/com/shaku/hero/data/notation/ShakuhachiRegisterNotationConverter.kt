package com.shaku.hero.data.notation

import com.shaku.hero.data.ShakuhachiRegister

object ShakuhachiRegisterNotationConverter {
  fun getLabel(
    register: ShakuhachiRegister,
    glyphSet: RegisterGlyphSet,
  ): String = converterFor(glyphSet).getLabel(register)

  fun getGlyph(
    register: ShakuhachiRegister,
    glyphSet: RegisterGlyphSet,
  ): String = converterFor(glyphSet).getGlyph(register)

  fun getPatterns(glyphSet: RegisterGlyphSet): List<RegisterPattern> = converterFor(glyphSet).patterns

  fun parseLabel(
    label: String,
    glyphSet: RegisterGlyphSet,
  ): ShakuhachiRegister? {
    val trimmed = label.trim()
    if (trimmed.isEmpty()) return null
    return getPatterns(glyphSet).firstOrNull { it.pattern == trimmed }?.register
  }

  fun matchAt(
    input: String,
    startIndex: Int,
    glyphSet: RegisterGlyphSet,
  ): RegisterMatch? {
    if (startIndex < 0 || startIndex >= input.length) return null
    for (pattern in getPatterns(glyphSet)) {
      if (input.startsWith(pattern.pattern, startIndex)) {
        return RegisterMatch(pattern.register, pattern.pattern.length)
      }
    }
    return null
  }

  private fun converterFor(glyphSet: RegisterGlyphSet): RegisterGlyphConverter =
    RegisterGlyphConverters.forGlyphSet(glyphSet)
}
