package com.shaku.hero.data.notation

import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister

object NotationDisplayUtils {
  fun getNoteGlyph(
    note: ShakuhachiNote,
    glyphSet: NoteGlyphSet,
  ): String = ShakuhachiNoteNotationConverter.getNoteGlyph(note, glyphSet)

  fun getRegisterGlyph(
    register: ShakuhachiRegister,
    glyphSet: RegisterGlyphSet,
  ): String = ShakuhachiRegisterNotationConverter.getGlyph(register, glyphSet)

  fun getMeriSymbol(
    note: ShakuhachiNote,
    glyphSet: NoteGlyphSet,
  ): String = ShakuhachiNoteNotationConverter.getMeriSymbol(note, glyphSet)
}
