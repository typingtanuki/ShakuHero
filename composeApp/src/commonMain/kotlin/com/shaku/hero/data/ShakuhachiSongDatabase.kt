package com.shaku.hero.data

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
      midiSongs = midiShakuConverter.loadMidiSongs()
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
