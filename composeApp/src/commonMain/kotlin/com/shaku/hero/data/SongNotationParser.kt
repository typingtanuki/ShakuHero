package com.shaku.hero.data

import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.notation.RegisterGlyphSet
import com.shaku.hero.data.notation.ShakuhachiNoteNotationConverter
import com.shaku.hero.data.notation.ShakuhachiRegisterNotationConverter
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.round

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
   * Supports expression parameters in parentheses: ロ(duration,vibrato,attack,release)
   * Supports duration suffixes: |, ||, -, --, ~
   * Supports 0 as a pause (rest).
   * Supports / as a phrase separator.
   */
  fun parseNotation(notation: String): List<ShakuhachiNoteWithRegister> {
    if (notation.isBlank()) return emptyList()
    validateBrackets(notation)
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
      var tremolo = 0f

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
            tremolo = 1.0f
            i++
          }
          else -> break
        }
      }

      var noteDuration = duration
      var vibrato = 0f
      var attack = 1.0f
      var release = 0.5f

      // 4. Parse brackets notation
      if (i < notation.length && notation[i] == '(') {
        val endIdx = notation.indexOf(')', i)
        val content = notation.substring(i + 1, endIdx)
        if (content.isNotBlank()) {
          val params = content.split(',')
          if (params.isNotEmpty()) {
            val p0 = params[0].trim().toIntOrNull()
            if (p0 != null) {
              noteDuration = p0
            }
          }
          // Param index 1 was pauseDuration, now ignored or shifted.
          // For backward compatibility with notation that might still have it, we check if there are more params.
          var paramOffset = 0
          if (params.size >= 2 && params[1].trim().toIntOrNull() != null) {
            // If second param is a number, it's likely the old pauseDuration.
            // We should probably handle it by adding a separate rest note if it's > 0.
            val p1 = params[1].trim().toInt()
            if (p1 > 0) {
              // We'll add this rest after the current note
              // But let's finish parsing current note first.
            }
            paramOffset = 1
          }

          if (params.size >= 2 + paramOffset) vibrato = params[1 + paramOffset].trim().toFloatOrNull() ?: vibrato
          if (params.size >= 3 + paramOffset) attack = params[2 + paramOffset].trim().toFloatOrNull() ?: attack
          if (params.size >= 4 + paramOffset) release = params[3 + paramOffset].trim().toFloatOrNull() ?: release

          // If we had a pauseDuration, we need to handle it.
          // Actually, let's keep it simple and just migrate the parser to NOT expect it, but handle it if present.
        }
        i = endIdx + 1
      }

      notes.add(
        ShakuhachiNoteWithRegister(
          note = if (isRest) ShakuhachiNote.REST else (np?.note ?: ShakuhachiNote.RO),
          register = activeRegister,
          noteDuration = noteDuration,
          vibrato = vibrato,
          tremolo = tremolo,
          attackStrength = attack,
          releaseStrength = release,
        ),
      )

      // Handle legacy pauseDuration if it was in brackets
      if (i > 0 && notation.getOrNull(i - 1) == ')') {
        val startBrace = notation.lastIndexOf('(', i - 1)
        if (startBrace != -1) {
          val content = notation.substring(startBrace + 1, i - 1)
          val params = content.split(',')
          if (params.size >= 2) {
            val p1 = params[1].trim().toIntOrNull()
            if (p1 != null && p1 > 0) {
              notes.add(
                ShakuhachiNoteWithRegister(
                  note = ShakuhachiNote.REST,
                  register = activeRegister,
                  noteDuration = p1,
                ),
              )
            }
          }
        }
      }
    }

    return notes
  }

  private fun validateBrackets(notation: String) {
    var depth = 0
    for (char in notation) {
      if (char == '(') depth++
      if (char == ')') depth--
      if (depth < 0) throw IllegalArgumentException("Unmatched closing bracket")
    }
    if (depth != 0) throw IllegalArgumentException("Unmatched opening bracket")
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

      val isDefaultExtraParams =
        note.vibrato == 0f &&
          note.attackStrength == 1.0f &&
          note.releaseStrength == 0.5f

      if (isDefaultExtraParams) {
        val notePart = StringBuilder()

        var noteOk = false
        if (note.note != ShakuhachiNote.REST) {
          notePart.append(ShakuhachiNoteNotationConverter.getLabel(note.note, NoteGlyphSet.KINKO_KANA))
          noteOk = appendSuffixes(notePart, note.noteDuration, note.tremolo > 0f)
        } else {
          notePart.append('0')
          noteOk = appendSuffixes(notePart, note.noteDuration, note.tremolo > 0f)
        }

        if (noteOk) {
          sb.append(notePart)
          continue
        }
      }

      // Fallback
      if (note.note != ShakuhachiNote.REST) {
        sb.append(ShakuhachiNoteNotationConverter.getLabel(note.note, NoteGlyphSet.KINKO_KANA))
      } else {
        sb.append('0')
      }
      val v = format(note.vibrato)
      val a = format(note.attackStrength)
      val r = format(note.releaseStrength)
      sb.append("(${note.noteDuration},$v,$a,$r)")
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

  private fun format(value: Float): String {
    val rounded = round(value * 10) / 10.0
    val s = rounded.toString()
    return if (s.endsWith(".0")) s.substringBefore(".0") else s
  }
}
