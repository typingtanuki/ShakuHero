package com.shaku.hero.data

import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.notation.RegisterGlyphSet
import com.shaku.hero.data.notation.ShakuhachiNoteNotationConverter
import com.shaku.hero.data.notation.ShakuhachiRegisterNotationConverter
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

/**
 * Utility for parsing song notation
 */
object SongNotationParser {
  // Map of note patterns to ShakuhachiNote
  private val notePatterns: List<NotationPattern> =
    ShakuhachiNoteNotationConverter.getPatterns(NoteGlyphSet.KINKO_KANA)

  /**
   * Parse song notation into individual notes
   * Handles register changes using 乙(otsu), 甲(kan), 大甲(daikan) characters as stateful prefixes.
   * Supports compound notes like リメ, ロメ, リ大メ, etc.
   * Supports duration suffixes: |, ||, -, --, ~
   * Supports 0 as a pause (rest).
   * Supports / as a phrase separator.
   */
  fun parseNotation(notation: String): List<ShakuhachiNoteWithRegister> {
    if (notation.isBlank()) return emptyList()
    val notes = mutableListOf<ShakuhachiNoteWithRegister>()
    var i = 0
    var activeRegister = ShakuhachiRegister.OTSU

    while (i < notation.length) {
      if (notation[i].isWhitespace()) {
        i++
        continue
      }

      if (notation[i] == '/') {
        // Phrase separator
        notes.add(
          ShakuhachiNoteWithRegister(
            note = ShakuhachiNote.PHRASE_END,
            register = activeRegister,
            noteDuration = 0,
          ),
        )
        i++
        continue
      }

      // 1. Check for register marker (state change)
      val registerMatch = ShakuhachiRegisterNotationConverter.matchAt(notation, i, RegisterGlyphSet.KANJI)
      if (registerMatch != null) {
        activeRegister = registerMatch.register
        i += registerMatch.length
        continue
      }

      var isRest = false
      var np: NotationPattern? = null

      // 2. Parse note or '0'
      if (notation[i] == '0') {
        isRest = true
        i++
      } else {
        np = notePatterns.find { notation.startsWith(it.pattern, i) }
          ?: throw IllegalArgumentException("Invalid note symbol at index $i: '${notation[i]}'")
        i += np.pattern.length
      }

      var duration = 4
      var tremoloSuffixPresent = false

      // 3. Parse duration suffixes: |, -, ~
      while (i < notation.length) {
        val c = notation[i]
        when (c) {
          '|' -> {
            duration /= 2
            i++
          }

          '-' -> {
            duration += 4
            i++
          }

          '~' -> {
            duration += 4
            tremoloSuffixPresent = true
            i++
          }

          else -> break
        }
      }

      val noteDuration = duration
      var tremoloAmplitudeValue = 0f

      // Calculate tremolo if '~' suffix was present and it's a note (not a rest)
      if (tremoloSuffixPresent && !isRest) {
        val currentNote = np?.note ?: ShakuhachiNote.RO // Default to RO, though np should be non-null for non-rests
        tremoloAmplitudeValue = calculateTremoloAmplitude(currentNote, activeRegister)
      }

      notes.add(
        ShakuhachiNoteWithRegister(
          note = if (isRest) ShakuhachiNote.REST else (np?.note ?: ShakuhachiNote.RO),
          register = activeRegister,
          noteDuration = noteDuration,
          vibrato = 0f,
          tremoloAmplitude = tremoloAmplitudeValue,
          attackStrength = 1.0f,
          releaseStrength = 0.5f,
        ),
      )
    }

    return notes
  }

  /**
   * Convert list of notes back to notation string
   */
  fun toNotationString(notes: List<ShakuhachiNoteWithRegister>): String {
    val sb = StringBuilder()
    var currentRegister: ShakuhachiRegister? = null

    for (note in notes) {
      if (note.note == ShakuhachiNote.PHRASE_END) {
        sb.append('/')
        continue
      }

      if (note.register != currentRegister && note.note != ShakuhachiNote.REST) {
        sb.append(ShakuhachiRegisterNotationConverter.getLabel(note.register, RegisterGlyphSet.KANJI))
        currentRegister = note.register
      }

      if (note.note != ShakuhachiNote.REST) {
        sb.append(ShakuhachiNoteNotationConverter.getLabel(note.note, NoteGlyphSet.KINKO_KANA))
      } else {
        sb.append('0')
      }
      appendSuffixes(sb, note.noteDuration, note.tremoloAmplitude > 0f)
    }
    return sb.toString()
  }

  private fun appendSuffixes(
    sb: StringBuilder,
    duration: Int,
    hasTremolo: Boolean,
  ): Boolean {
    if (duration == 4 && !hasTremolo) return true
    if (duration == 0 && !hasTremolo) return true

    val tempSb = StringBuilder()
    if (duration < 4 && duration > 0) {
      if (hasTremolo) return false
      var curD = 4
      while (curD > duration && curD % 2 == 0) {
        tempSb.append('|')
        curD /= 2
      }
      if (curD == duration) {
        sb.append(tempSb)
        return true
      }
    } else if (duration > 4) {
      var curD = 4
      val char = if (hasTremolo) '~' else '-'
      while (curD < duration) {
        tempSb.append(char)
        curD += 4
      }
      if (curD == duration) {
        sb.append(tempSb)
        return true
      }
    }
    return false
  }

  private fun getAbsoluteSemitone(
    note: ShakuhachiNote,
    register: ShakuhachiRegister,
  ): Int = note.intervalFromRo + register.registerShift

  /**
   * Scales tremolo amplitude based on note frequency (absolute semitone) and register.
   * - Dai-kan: 1.0
   * - Kan: between 1.0 and 0.75 (lower frequency -> higher tremolo)
   * - Otsu: between 0.8 and 0.5 (lower frequency -> higher tremolo)
   */
  private fun calculateTremoloAmplitude(
    note: ShakuhachiNote,
    register: ShakuhachiRegister,
  ): Float {
    if (note == ShakuhachiNote.REST || note == ShakuhachiNote.PHRASE_END) return 0f

    val absoluteSemitone = getAbsoluteSemitone(note, register).toFloat()

    return when (register) {
      ShakuhachiRegister.DAI_KAN -> {
        1.0f
      }

      ShakuhachiRegister.KAN -> {
        // Range for KAN: RO_M (-1 + 12 = 11) to HI (12 + 12 = 24)
        val minSemiKan = 11f
        val maxSemiKan = 24f
        val rangeKan = maxSemiKan - minSemiKan

        // Normalize absoluteSemitone to a 0-1 scale within the KAN range
        val normalizedSemi = (absoluteSemitone - minSemiKan) / rangeKan

        // Map normalizedSemi [0, 1] to tremolo range [1.0, 0.75]
        // Lower semitone (0 on normalized) should be 1.0, higher semitone (1 on normalized) should be 0.75
        val maxTremoloKan = 1.0f
        val minTremoloKan = 0.75f
        maxTremoloKan - (normalizedSemi.coerceIn(0f, 1f) * (maxTremoloKan - minTremoloKan))
      }

      ShakuhachiRegister.OTSU -> {
        // Range for OTSU: RO_M (-1 + 0 = -1) to HI (12 + 0 = 12)
        val minSemiOtsu = -1f
        val maxSemiOtsu = 12f
        val rangeOtsu = maxSemiOtsu - minSemiOtsu

        // Normalize absoluteSemitone to a 0-1 scale within the OTSU range
        val normalizedSemi = (absoluteSemitone - minSemiOtsu) / rangeOtsu

        // Map normalizedSemi [0, 1] to tremolo range [0.8, 0.5]
        // Lower semitone (0 on normalized) should be 0.8, higher semitone (1 on normalized) should be 0.5
        val maxTremoloOtsu = 0.8f
        val minTremoloOtsu = 0.5f
        maxTremoloOtsu - (normalizedSemi.coerceIn(0f, 1f) * (maxTremoloOtsu - minTremoloOtsu))
      }
    }
  }
}
