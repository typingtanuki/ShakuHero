package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.round

/**
 * Utility for parsing song notation
 */
object SongNotationParser {
  // Map of note patterns to ShakuhachiNote
  private val notePatterns: List<NotationPattern> =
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
    )

  /**
   * Parse song notation into individual notes
   * Handles register changes using 乙(otsu), 甲(kan), 大甲(daikan) characters
   * Supports compound notes like リメ, ロメ, リ大メ, etc.
   * Supports expression parameters in parentheses: ロ(duration,pause,vibrato,attack,release)
   */
  fun parseNotation(notation: String): List<ShakuhachiNoteWithRegister> {
    if (notation.isBlank()) return emptyList()
    validateBrackets(notation)
    val notes = mutableListOf<ShakuhachiNoteWithRegister>()
    var i = 0

    while (i < notation.length) {
      val char = notation[i]
      if (char.isWhitespace()) {
        i++
        continue
      }

      // Standalone register markers or brackets are errors at the start of a note block
      if (char == '乙' || char == '甲' || char == '(' || char == ')' || char == ',') {
        throw IllegalArgumentException("Unexpected character '$char' at index $i. Expected a note symbol.")
      }
      if (notation.startsWith("大甲", i)) {
        throw IllegalArgumentException("Unexpected '大甲' at index $i. Expected a note symbol.")
      }

      val np =
        notePatterns.find { notation.startsWith(it.pattern, i) }
          ?: throw IllegalArgumentException("Invalid note symbol at index $i: '$char'")

      var currentPos = i + np.pattern.length

      // Check for register change markers after the note
      val regChange = getRegisterChange(notation, i, np.pattern.length)
      currentPos += regChange.length

      var noteDuration = 4
      var pauseDuration = 0
      var vibrato = 0f
      var attack = 1.0f
      var release = 0.5f

      if (currentPos < notation.length && notation[currentPos] == '(') {
        val endIdx = notation.indexOf(')', currentPos)
        // Brackets are balanced by validateBrackets
        val content = notation.substring(currentPos + 1, endIdx)
        if (content.isBlank()) throw IllegalArgumentException("Empty parameters in brackets at index $currentPos")

        val params = content.split(',')
        if (params.size != 5) {
          throw IllegalArgumentException(
            "Expected 5 parameters (duration,pause,vibrato,attack,release) in brackets at index $currentPos, found ${params.size}",
          )
        }

        noteDuration =
          params[0].trim().toIntOrNull()
            ?: throw IllegalArgumentException("Invalid note duration '${params[0]}' at index $currentPos. Must be an integer.")
        pauseDuration =
          params[1].trim().toIntOrNull()
            ?: throw IllegalArgumentException("Invalid pause duration '${params[1]}' at index $currentPos. Must be an integer.")
        vibrato =
          params[2].trim().toFloatOrNull()
            ?: throw IllegalArgumentException("Invalid vibrato '${params[2]}' at index $currentPos. Must be a number.")
        attack =
          params[3].trim().toFloatOrNull()
            ?: throw IllegalArgumentException("Invalid attack strength '${params[3]}' at index $currentPos. Must be a number.")
        release =
          params[4].trim().toFloatOrNull()
            ?: throw IllegalArgumentException("Invalid release strength '${params[4]}' at index $currentPos. Must be a number.")

        // Sanity checks
        if (noteDuration <= 0) throw IllegalArgumentException("Note duration must be positive (found $noteDuration) at index $currentPos")
        if (pauseDuration <
          0
        ) {
          throw IllegalArgumentException("Pause duration cannot be negative (found $pauseDuration) at index $currentPos")
        }
        if (vibrato < 0f ||
          vibrato > 1.0f
        ) {
          throw IllegalArgumentException("Vibrato must be between 0.0 and 1.0 (found $vibrato) at index $currentPos")
        }
        if (attack < 0f ||
          attack > 1.0f
        ) {
          throw IllegalArgumentException("Attack strength must be between 0.0 and 1.0 (found $attack) at index $currentPos")
        }
        if (release < 0f ||
          release > 1.0f
        ) {
          throw IllegalArgumentException("Release strength must be between 0.0 and 1.0 (found $release) at index $currentPos")
        }

        currentPos = endIdx + 1
      }

      notes.add(
        ShakuhachiNoteWithRegister(
          note = np.note,
          register = regChange.register,
          noteDuration = noteDuration,
          pauseDuration = pauseDuration,
          vibrato = vibrato,
          attackStrength = attack,
          releaseStrength = release,
        ),
      )
      i = currentPos
    }

    return normalizeDurations(notes)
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

  private fun normalizeDurations(notes: List<ShakuhachiNoteWithRegister>): List<ShakuhachiNoteWithRegister> {
    if (notes.isEmpty()) return notes
    var currentNotes = notes
    while (currentNotes.all { it.noteDuration < 4 }) {
      currentNotes =
        currentNotes.map {
          it.copy(
            noteDuration = it.noteDuration * 2,
            pauseDuration = it.pauseDuration * 2,
          )
        }
    }
    return currentNotes
  }

  /**
   * Convert list of notes back to notation string
   */
  fun toNotationString(notes: List<ShakuhachiNoteWithRegister>): String {
    val sb = StringBuilder()
    for (note in notes) {
      sb.append(note.note.label)
      when (note.register) {
        ShakuhachiRegister.OTSU -> sb.append("乙")
        ShakuhachiRegister.KAN -> sb.append("甲")
        ShakuhachiRegister.DAI_KAN -> sb.append("大甲")
      }
      if (note.noteDuration != 4 ||
        note.pauseDuration != 0 ||
        note.vibrato != 0f ||
        note.attackStrength != 1.0f ||
        note.releaseStrength != 0.5f
      ) {
        val v = format(note.vibrato)
        val a = format(note.attackStrength)
        val r = format(note.releaseStrength)
        sb.append("(${note.noteDuration},${note.pauseDuration},$v,$a,$r)")
      }
    }
    return sb.toString()
  }

  private fun format(value: Float): String {
    val rounded = round(value * 10) / 10.0
    val s = rounded.toString()
    return if (s.endsWith(".0")) s.substringBefore(".0") else s
  }

  private fun getRegisterChange(
    notation: String,
    start: Int,
    noteLen: Int,
  ): RegisterChange {
    val idx = start + noteLen
    return when {
      idx < notation.length && notation[idx] == '乙' ->
        RegisterChange(ShakuhachiRegister.OTSU, 1)

      idx < notation.length && notation[idx] == '甲' ->
        RegisterChange(ShakuhachiRegister.KAN, 1)

      idx + 1 < notation.length && notation[idx] == '大' && notation[idx + 1] == '甲' ->
        RegisterChange(ShakuhachiRegister.DAI_KAN, 2)

      else -> RegisterChange(ShakuhachiRegister.OTSU, 0)
    }
  }
}
