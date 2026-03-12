package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

/**
 * Utility for parsing song notation
 */
object SongNotationParser {
  /**
   * Parse song notation into individual notes
   * Handles register changes using 乙(otsu), 甲(kan), 大甲(daikan) characters
   * Supports compound notes like リメ, ロメ, リ大メ, etc.
   * Supports expression parameters in parentheses: ロ(duration,pause,vibrato,attack,release)
   */
  fun parseNotation(notation: String): List<ShakuhachiNoteWithRegister> {
    val notes = mutableListOf<ShakuhachiNoteWithRegister>()
    var i = 0

    // Map of note patterns to ShakuhachiNote
    val notePatterns: List<NotationPattern> =
      listOf(
        // 3-char notes (dai meri)
        NotationPattern("リ大メ", ShakuhachiNote.RI_DM),
        NotationPattern("ツ大メ", ShakuhachiNote.TSU_DM),
        // 2-char meri notes
        NotationPattern("リメ", ShakuhachiNote.RI_M),
        NotationPattern("ロメ", ShakuhachiNote.RO_M),
        NotationPattern("ツメ", ShakuhachiNote.TSU_M),
        NotationPattern("レメ", ShakuhachiNote.RE_M),
        NotationPattern("チメ", ShakuhachiNote.CHI_M),
        NotationPattern("ヒメ", ShakuhachiNote.HI_M),
        // 1-char notes
        NotationPattern("ロ", ShakuhachiNote.RO),
        NotationPattern("ツ", ShakuhachiNote.TSU),
        NotationPattern("レ", ShakuhachiNote.RE),
        NotationPattern("チ", ShakuhachiNote.CHI),
        NotationPattern("リ", ShakuhachiNote.RI),
        NotationPattern("ヒ", ShakuhachiNote.HI),
      )

    while (i < notation.length) {
      // Skip standalone register markers (shouldn't happen in valid notation)
      if (notation[i] == '乙' || notation[i] == '甲') {
        i += 1
        continue
      }
      if (notation[i] == '大' && notation.getOrNull(i + 1) == '甲') {
        i += 2
        continue
      }

      // Check for register change markers after the note
      fun getRegisterChange(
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

      var matched = false
      for (np in notePatterns) {
        if (notation.startsWith(np.pattern, i)) {
          val regChange = getRegisterChange(i, np.pattern.length)
          var nextI = i + np.pattern.length + regChange.length

          var noteDuration = 4
          var pauseDuration = 0
          var vibrato = 0f
          var attack = 1.0f
          var release = 0.5f

          if (nextI < notation.length && notation[nextI] == '(') {
            val endIdx = notation.indexOf(')', nextI)
            if (endIdx != -1) {
              val params = notation.substring(nextI + 1, endIdx).split(',')
              noteDuration = params.getOrNull(0)?.toIntOrNull() ?: 4
              pauseDuration = params.getOrNull(1)?.toIntOrNull() ?: 0
              vibrato = params.getOrNull(2)?.toFloatOrNull() ?: 0f
              attack = params.getOrNull(3)?.toFloatOrNull() ?: 1.0f
              release = params.getOrNull(4)?.toFloatOrNull() ?: 0.5f
              nextI = endIdx + 1
            }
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
          i = nextI
          matched = true
          break
        }
      }
      if (!matched) {
        // Unknown character, skip or add as unknown (default to Ro Otsu)
        notes.add(
          ShakuhachiNoteWithRegister(
            ShakuhachiNote.RO,
            ShakuhachiRegister.OTSU,
            4,
            0,
          ),
        )
        i += 1
      }
    }

    return notes
  }
}
