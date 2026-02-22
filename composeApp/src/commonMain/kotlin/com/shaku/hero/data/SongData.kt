package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

/**
 * Data class representing a Shakuhachi song
 */
data class ShakuhachiSong(
    val id: String,
    val title: String,
    val description: String,
    val notes: List<ShakuhachiNoteWithRegister>,
    val difficulty: Int = 1, // 1-5 scale
    val traditional: Boolean = false, // Whether it's a traditional song
    val composer: String? = null, // Composer name if known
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
                description = "A simple practice song for beginners",
                notes = SongNotationParser.parseNotation("ロツレチリメロメツメレメチメリ"),
                difficulty = 1,
                traditional = false,
            ),
            ShakuhachiSong(
                id = "sample2",
                title = "Sample Song 2",
                description = "Intermediate song with register changes",
                notes = SongNotationParser.parseNotation("ロツレチリロ乙ツ甲レ大甲チ乙リ甲"),
                difficulty = 2,
                traditional = false,
            ),
            ShakuhachiSong(
                id = "traditional1",
                title = "Traditional Piece",
                description = "A traditional Shakuhachi honkyoku",
                notes = SongNotationParser.parseNotation("ロメツメレメチメリロツレチリ"),
                difficulty = 3,
                traditional = true,
            ),
            ShakuhachiSong(
                id = "practice1",
                title = "Practice Exercise",
                description = "Exercise for register transitions",
                notes = SongNotationParser.parseNotation("ロツレチリロ乙ツ甲レ大甲チ乙リ甲ロツレチリ"),
                difficulty = 2,
                traditional = false,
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

        return allSongs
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

        return allSongs
    }

    /**
     * Get traditional songs only (including MIDI songs)
     */
    suspend fun getTraditionalSongs(): List<ShakuhachiSong> {
        val allSongs = mutableListOf<ShakuhachiSong>()

        // Add sample songs
        allSongs.addAll(sampleSongs.filter { it.traditional })

        // Add MIDI songs (they are marked as traditional)
        if (midiSongs == null) {
            midiSongs = MidiShakuConverter.loadMidiSongs()
        }

        if (midiSongs != null) {
            allSongs.addAll(midiSongs!!.filter { it.traditional })
        }

        return allSongs
    }

    /**
     * Get practice songs only (excluding MIDI songs)
     */
    suspend fun getPracticeSongs(): List<ShakuhachiSong> {
        val allSongs = mutableListOf<ShakuhachiSong>()

        // Add sample songs
        allSongs.addAll(sampleSongs.filter { !it.traditional })

        return allSongs
    }
}

/**
 * Utility for parsing song notation
 */

object SongNotationParser {
    /**
     * Parse song notation into individual notes
     * Handles register changes using 乙(otsu), 甲(kan), 大甲(daikan) characters
     */
    fun parseNotation(notation: String): List<ShakuhachiNoteWithRegister> {
        val notes = mutableListOf<ShakuhachiNoteWithRegister>()
        var i = 0
        val defaultPause = 500L

        while (i < notation.length) {
            val char = notation[i]

            // Check for register change markers
            val registerChange =
                when {
                    i + 1 < notation.length && notation[i + 1] == '乙' -> ShakuhachiRegister.OTSU
                    i + 1 < notation.length && notation[i + 1] == '甲' -> ShakuhachiRegister.KAN
                    i + 1 < notation.length && notation[i + 1] == '大' && notation.getOrNull(i + 2) == '甲' -> ShakuhachiRegister.DAI_KAN
                    else -> null
                }

            when (char) {
                'ロ' -> {
                    if (registerChange != null) {
                        notes.add(ShakuhachiNoteWithRegister(ShakuhachiNote.RO, registerChange, 1, 0))
                        i += if (registerChange == ShakuhachiRegister.DAI_KAN) 3 else 2 // Skip register marker
                    } else {
                        notes.add(ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 1, 0))
                        i += 1
                    }
                }

                'ツ' -> {
                    if (registerChange != null) {
                        notes.add(ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, registerChange, 1, 0))
                        i += if (registerChange == ShakuhachiRegister.DAI_KAN) 3 else 2 // Skip register marker
                    } else {
                        notes.add(ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 1, 0))
                        i += 1
                    }
                }

                'レ' -> {
                    if (registerChange != null) {
                        notes.add(ShakuhachiNoteWithRegister(ShakuhachiNote.RE, registerChange, 1, 0))
                        i += if (registerChange == ShakuhachiRegister.DAI_KAN) 3 else 2 // Skip register marker
                    } else {
                        notes.add(ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.OTSU, 1, 0))
                        i += 1
                    }
                }

                'チ' -> {
                    if (registerChange != null) {
                        notes.add(ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, registerChange, 1, 0))
                        i += if (registerChange == ShakuhachiRegister.DAI_KAN) 3 else 2 // Skip register marker
                    } else {
                        notes.add(ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.OTSU, 1, 0))
                        i += 1
                    }
                }

                'リ' -> {
                    if (registerChange != null) {
                        notes.add(ShakuhachiNoteWithRegister(ShakuhachiNote.RI, registerChange, 1, 0))
                        i += if (registerChange == ShakuhachiRegister.DAI_KAN) 3 else 2 // Skip register marker
                    } else {
                        notes.add(ShakuhachiNoteWithRegister(ShakuhachiNote.RI, ShakuhachiRegister.OTSU, 1, 0))
                        i += 1
                    }
                }

                'メ' -> {
                    if (registerChange != null) {
                        notes.add(ShakuhachiNoteWithRegister(ShakuhachiNote.RE_M, registerChange, 1, 0))
                        i += if (registerChange == ShakuhachiRegister.DAI_KAN) 3 else 2 // Skip register marker
                    } else {
                        notes.add(ShakuhachiNoteWithRegister(ShakuhachiNote.RE_M, ShakuhachiRegister.OTSU, 1, 0))
                        i += 1
                    }
                }

                '乙', '甲', '大' -> {
                    // Skip standalone register markers (shouldn't happen in valid notation)
                    i += if (char == '大' && notation.getOrNull(i + 1) == '甲') 2 else 1
                }

                else -> {
                    // Unknown character, skip or add as unknown
                    notes.add(
                        ShakuhachiNoteWithRegister(
                            ShakuhachiNote.RO,
                            ShakuhachiRegister.OTSU,
                            1,
                            0
                        ),
                    ) // Default to Ro Otsu
                    i += 1
                }
            }
        }

        // Set pauseDuration for each note except the last
        for (j in 0 until notes.size - 1) {
            notes[j] = notes[j].copy(pauseDuration = defaultPause)
        }
        // Last note: pauseDuration = 0

        return notes
    }
}
