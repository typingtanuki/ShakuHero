package com.shaku.hero.data.notation

import com.shaku.hero.data.NotationPattern
import com.shaku.hero.data.ShakuhachiNote

object ShakuhachiNoteNotationConverter {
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

  fun getPatterns(glyphSet: NoteGlyphSet): List<NotationPattern> = NoteGlyphConverters.forGlyphSet(glyphSet).patterns
}
