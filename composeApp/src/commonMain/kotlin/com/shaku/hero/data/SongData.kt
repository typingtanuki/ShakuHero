package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

/**
 * Data class representing a Shakuhachi song
 */
data class ShakuhachiSong(
  val id: String,
  val title: String,
  val notes: List<ShakuhachiNoteWithRegister>,
  // 1-5 scale
  val difficulty: Int = 1,
)

/**
 * Song database containing Shakuhachi songs
 */
object ShakuhachiSongDatabase {
  // Sample songs - these would be expanded in a real app
  private val sampleSongs =
    listOf(
      ShakuhachiSong(
        id = "sample1",
        title = "Sample Song 1",
        notes = SongNotationParser.parseNotation("ロツレチリメロメツメレメチメリ"),
        difficulty = 1,
      ),
      ShakuhachiSong(
        id = "sample2",
        title = "Sample Song 2",
        notes = SongNotationParser.parseNotation("ロツレチリロ乙ツ甲レ大甲チ乙リ甲"),
        difficulty = 2,
      ),
      ShakuhachiSong(
        id = "traditional1",
        title = "Traditional Piece",
        notes = SongNotationParser.parseNotation("ロメツメレメチメリロツレチリ"),
        difficulty = 3,
      ),
      ShakuhachiSong(
        id = "practice1",
        title = "Practice Exercise",
        notes = SongNotationParser.parseNotation("ロツレチリロ乙ツ甲レ大甲チ乙リ甲ロツレチリ"),
        difficulty = 2,
      ),
    )

  // MIDI songs will be loaded lazily
  private var midiSongs: List<ShakuhachiSong>? = null

  /**
   * Get all available songs (including MIDI songs)
   */
  suspend fun getAllSongs(): List<ShakuhachiSong> {
    val allSongs = mutableListOf<ShakuhachiSong>()

    // Add sample songs first
    allSongs.addAll(sampleSongs)

    // Load MIDI songs lazily and add them at the end (bottom of list)
    if (midiSongs == null) {
      midiSongs = MidiShakuConverter.loadMidiSongs()
    }

    if (midiSongs != null) {
      allSongs.addAll(midiSongs!!)
    }

    return allSongs.sortedBy { it.title }
  }

  /**
   * Get song by ID (including MIDI songs)
   */
  suspend fun getSongById(id: String): ShakuhachiSong? {
    // Check sample songs first
    val sampleSong = sampleSongs.find { it.id == id }
    if (sampleSong != null) return sampleSong

    // Then check MIDI songs
    if (midiSongs == null) {
      midiSongs = MidiShakuConverter.loadMidiSongs()
    }

    return midiSongs?.find { it.id == id }
  }

  /**
   * Get songs by difficulty level (including MIDI songs)
   */
  suspend fun getSongsByDifficulty(difficulty: Int): List<ShakuhachiSong> {
    val allSongs = mutableListOf<ShakuhachiSong>()

    // Add sample songs
    allSongs.addAll(sampleSongs.filter { it.difficulty == difficulty })

    // Add MIDI songs
    if (midiSongs == null) {
      midiSongs = MidiShakuConverter.loadMidiSongs()
    }

    if (midiSongs != null) {
      allSongs.addAll(midiSongs!!.filter { it.difficulty == difficulty })
    }

    return allSongs.sortedBy { it.title }
  }
}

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
    val notePatterns: List<Pair<String, ShakuhachiNote>> =
      listOf(
        // 3-char notes (dai meri)
        "リ大メ" to ShakuhachiNote.RI_DM,
        "ツ大メ" to ShakuhachiNote.TSU_DM,
        // 2-char meri notes
        "リメ" to ShakuhachiNote.RI_M,
        "ロメ" to ShakuhachiNote.RO_M,
        "ツメ" to ShakuhachiNote.TSU_M,
        "レメ" to ShakuhachiNote.RE_M,
        "チメ" to ShakuhachiNote.CHI_M,
        "ヒメ" to ShakuhachiNote.HI_M,
        // 1-char notes
        "ロ" to ShakuhachiNote.RO,
        "ツ" to ShakuhachiNote.TSU,
        "レ" to ShakuhachiNote.RE,
        "チ" to ShakuhachiNote.CHI,
        "リ" to ShakuhachiNote.RI,
        "ヒ" to ShakuhachiNote.HI,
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
      ): Pair<ShakuhachiRegister, Int> {
        val idx = start + noteLen
        return when {
          idx < notation.length && notation[idx] == '乙' ->
            Pair(ShakuhachiRegister.OTSU, 1)

          idx < notation.length && notation[idx] == '甲' ->
            Pair(ShakuhachiRegister.KAN, 1)

          idx + 1 < notation.length && notation[idx] == '大' && notation[idx + 1] == '甲' ->
            Pair(ShakuhachiRegister.DAI_KAN, 2)

          else -> Pair(ShakuhachiRegister.OTSU, 0)
        }
      }

      var matched = false
      for ((pattern, note) in notePatterns) {
        if (notation.startsWith(pattern, i)) {
          val (register, regLen) = getRegisterChange(i, pattern.length)
          var nextI = i + pattern.length + regLen
          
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

          notes.add(ShakuhachiNoteWithRegister(
              note = note, 
              register = register, 
              noteDuration = noteDuration, 
              pauseDuration = pauseDuration,
              vibrato = vibrato,
              attackStrength = attack,
              releaseStrength = release
          ))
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
