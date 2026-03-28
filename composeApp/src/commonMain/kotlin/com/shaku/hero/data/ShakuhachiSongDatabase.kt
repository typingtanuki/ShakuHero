package com.shaku.hero.data

import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.toLowerCase

/**
 * Song database containing Shakuhachi songs
 */
class ShakuhachiSongDatabase(
  private val midiShakuConverter: MidiShakuConverter,
) {
  // Sample songs - these would be expanded in a real app
  private val sampleSongs =
    listOf(
      ShakuhachiSong(
        id = "timing-test1",
        title = "Timing Test 1",
        notes =
          SongNotationParser.parseNotation(
            "ロ|リ|ロ|リ|ロ|リ|",
          ),
        difficulty = 1,
      ),
      ShakuhachiSong(
        id = "timing-test2",
        title = "Timing Test 2",
        notes =
          SongNotationParser.parseNotation(
            "ロ||リ||ロ||リ||ロ||リ||ロ||リ||ロ||リ||ロ||リ||",
          ),
        difficulty = 1,
      ),
      ShakuhachiSong(
        id = "timing-test3",
        title = "Timing Test 3",
        notes =
          SongNotationParser.parseNotation(
            "ロリ|ロ|リ|ロ|",
          ),
        difficulty = 1,
      ),
      ShakuhachiSong(
        id = "timing-test4",
        title = "Timing Test 4",
        notes =
          SongNotationParser.parseNotation(
            "ロ-リ|ロ|",
          ),
        difficulty = 1,
      ),
      ShakuhachiSong(
        id = "timing-test5",
        title = "Timing Test 5",
        notes =
          SongNotationParser.parseNotation(
            "ロリ|ロ|リ|ロ|",
          ),
        difficulty = 1,
      ),
      ShakuhachiSong(
        id = "timing-test6",
        title = "Timing Test 6",
        notes =
          SongNotationParser.parseNotation(
            "ロ0リ|0|リ|ロ|",
          ),
        difficulty = 1,
      ),
      ShakuhachiSong(
        id = "sun-warm-embrace",
        title = "The Sun's Warm Embrace - GOT",
        notes =
          SongNotationParser.parseNotation(
            "リ||チ~~~/ レ||リ||レ~~~/ ロ||レ||ロ~~~/" +
              "甲ツメロ|乙リ|チ|レ|チ|0/ チ|リ|チ|レ|ツメレ/ チ-/" +
              "甲ロ-ツメ|レ-チ||レ||/ ツメ-ロ|乙リ-/" +
              "乙チ-レ-/ チ---/" +
              "甲チ-レ||チ||ツメ-/ ロ-ロ||乙リ||甲ツメ-/" +
              "乙リ甲ロ乙リ||甲ロ|ツメ|レ/ 乙リ甲ロ||乙リ||チ|レ|チ-/",
          ),
        timeSignature = TimeSignature.COMMON_TIME,
        difficulty = 1,
      ),
      ShakuhachiSong(
        id = "shadows-in-the-fog",
        title = "Shadows In The Fog - GOT",
        notes =
          SongNotationParser.parseNotation(
            "ロ-レ||チチ-/" +
              "リヒ|0||ロ||ツ-ツメ/" +
              "ロ----/" +
              "ロ--ツ|ロ|ツ||ロ||ツ-----/" +
              "ロ-レ||チ--レ||チ||/" +
              "レ----チ||/" +
              "甲チレ|ロ|ツメ--/" +
              "ロ|ツメ|ツレチ-/",
          ),
        timeSignature = TimeSignature.COMMON_TIME,
        difficulty = 1,
      ),
      ShakuhachiSong(
        id = "lament-of-the-storm",
        title = "Lament Of The Storm - GOT",
        notes =
          SongNotationParser.parseNotation(
            "甲ロレレ-ツレ||/ 乙ロ----/" +
              "乙ロレ--ツレ||/ 乙ロ----/" +
              "甲レレメレメ-チメレ||チ||/ 甲レ----/" +
              "乙ロリメ--チ|リ|/ リメ----",
          ),
        timeSignature = TimeSignature.COMMON_TIME,
        difficulty = 1,
      ),
      ShakuhachiSong(
        id = "chorus-of-raindrops",
        title = "A Chorus of Raindrops - GOT",
        notes =
          SongNotationParser.parseNotation(
            "乙ツ/ チ-ヒ-チ||レ||/ 乙チ---/" +
              "乙チ||レ-チ- ツ|/ ロ---/ ロ|レ|チチチ|リ-/" +
              "乙ヒ-乙ロ|/ 乙ツ~~~/ 0|チ|リ-チ||リ||ロ-/" +
              "乙ロロ||ツ||リ||ロ|チレ/ ツ---リ||/ チ-リロ-||/" +
              "乙レツチ||レ-/ レ-ツ|ツメ-ツ|/ ロ~~~/",
          ),
        timeSignature = TimeSignature.COMMON_TIME,
        difficulty = 1,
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
      midiSongs = midiShakuConverter.loadMidiSongs()
    }

    if (midiSongs != null) {
      allSongs.addAll(midiSongs!!)
    }

    return allSongs.sortedBy { it.title.toLowerCase(Locale.current) }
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
      midiSongs = midiShakuConverter.loadMidiSongs()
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
      midiSongs = midiShakuConverter.loadMidiSongs()
    }

    if (midiSongs != null) {
      allSongs.addAll(midiSongs!!.filter { it.difficulty == difficulty })
    }

    return allSongs.sortedBy { it.title }
  }

  fun getMidiShakuConverter() = midiShakuConverter
}
