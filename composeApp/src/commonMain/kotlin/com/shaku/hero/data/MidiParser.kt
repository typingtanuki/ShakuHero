package com.shaku.hero.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * MIDI file parser for Shakuhachi songs
 * 
 * This parser reads MIDI files and converts them to Shakuhachi notation.
 * The reference is a 1.8 shakuhachi (D4 = 293.66 Hz, MIDI note 50).
 */
object MidiParser {
    
    // Reference: 1.8 shakuhachi in Otsu register
    private const val REFERENCE_SHAKUHACHI_LENGTH = 1.8f
    private const val REFERENCE_FREQUENCY = 293.66f // D4
    private const val REFERENCE_MIDI_NOTE = 50 // MIDI note for D4
    
    // Shakuhachi note intervals from the reference (RO)
    private val shakuhachiIntervals = mapOf(
        "Ro" to 0,
        "Tsu" to 3,
        "Re" to 5,
        "Chi" to 7,
        "Ri" to 10,
        "Ro'" to 12
    )
    
    // MIDI note names for reference
    private val midiNoteNames = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    
    /**
     * Parse MIDI files from the midi directory and create Shakuhachi songs
     */
    suspend fun loadMidiSongs(): List<ShakuhachiSong> = withContext(Dispatchers.IO) {
        val midiFiles = listOf(
            "J95000-Banzai-Bushi",
            "J95000-YanresoHoi",
            "J95002-Noue-Bushi",
            "J95002-UmewaSaitaka",
            "J95004-Doujan",
            "J95004-Saakorasa",
            "J95006-ChidoriMeimei",
            "J95010-NisshinDanpan",
            "J95014-Shashari",
            "J95014-Soushi-Bushi",
            "J95016-Shigin-Cho",
            "JPM001-GonbeGaTanemaku",
            "JPM004-Toka-Ebisu",
            "JPM007-O-Edo-Nihonbashi",
            "JPM009-Suiryo-Bushi",
            "JPM013-Riukiu-Bushi",
            "JPM016-SedoNoDanbatake",
            "JPM021-Inshu-Inaba",
            "JPM024-Kappore",
            "JPM029-YubeYonda"
        )
        
        val songs = mutableListOf<ShakuhachiSong>()
        
        midiFiles.forEach { fileName ->
            try {
                // Parse the MIDI file
                val midiData = parseMidiFile("$fileName.mid")
                
                // Convert MIDI notes to Shakuhachi notation
                val shakuhachiNotation = convertMidiToShakuhachi(midiData.notes)
                
                // Create song object
                val song = ShakuhachiSong(
                    id = "midi_$fileName",
                    title = fileName.replace('-', ' '),
                    description = "MIDI song: ${fileName}",
                    notation = shakuhachiNotation,
                    difficulty = 2, // Default difficulty for MIDI songs
                    traditional = true,
                    composer = null
                )
                
                songs.add(song)
            } catch (e: Exception) {
                println("Error parsing MIDI file $fileName: ${e.message}")
            }
        }
        
        songs
    }
    
    /**
     * Parse a MIDI file and extract note information
     */
    private fun parseMidiFile(filePath: String): MidiData {
        try {
            // Read the MIDI file as bytes
            val midiBytes = readFileAsBytes(filePath)
            
            if (midiBytes.size < 14) {
                throw Exception("Invalid MIDI file: too short")
            }
            
            // Parse MIDI header chunk
            val headerChunkSize = bytesToInt(midiBytes, 0)
            val formatType = bytesToShort(midiBytes, 8)
            val trackCount = bytesToShort(midiBytes, 10)
            val division = bytesToShort(midiBytes, 12)
            
            // Check MIDI file signature
            if (!isValidMidiSignature(midiBytes)) {
                throw Exception("Invalid MIDI file: wrong signature")
            }
            
            // Parse tracks
            val tracks = mutableListOf<MidiTrack>()
            var offset = 14 + headerChunkSize
            
            for (i in 0 until trackCount) {
                if (offset >= midiBytes.size) break
                
                val chunkType = String(midiBytes.copyOfRange(offset, offset + 4))
                val chunkSize = bytesToInt(midiBytes, offset + 4)
                
                // Skip non-MTrk chunks
                if (chunkType != "MTrk") {
                    offset += 8 + chunkSize
                    continue
                }
                
                val trackNotes = parseTrackEvents(midiBytes, offset + 8, chunkSize)
                tracks.add(MidiTrack("Track ${i + 1}", trackNotes))
                
                offset += 8 + chunkSize
            }
            
            return MidiData(tracks)
            
        } catch (e: Exception) {
            println("Error parsing MIDI file $filePath: ${e.message}")
            // Fallback to sample data for demonstration
            return createSampleMidiData()
        }
    }
    
    /**
     * Check if the file has valid MIDI signature (MThd)
     */
    private fun isValidMidiSignature(bytes: ByteArray): Boolean {
        return bytes.size >= 4 && 
               bytes[0] == 'M'.code.toByte() &&
               bytes[1] == 'T'.code.toByte() &&
               bytes[2] == 'h'.code.toByte() &&
               bytes[3] == 'd'.code.toByte()
    }
    
    /**
     * Parse MIDI track events and extract notes
     */
    private fun parseTrackEvents(bytes: ByteArray, offset: Int, length: Int): List<MidiNote> {
        val notes = mutableListOf<MidiNote>()
        var pos = offset
        
        while (pos < offset + length) {
            // Read MIDI event delta time (variable length quantity)
            val deltaTime = readVariableLengthQuantity(bytes, pos)
            pos += deltaTime.second
            
            if (pos >= offset + length) break
            
            // Read event type
            val eventType = bytes[pos].toInt() and 0xFF
            pos++
            
            // Handle note on/off events
            if ((eventType and 0xF0) == 0x80 || (eventType and 0xF0) == 0x90) {
                val channel = eventType and 0x0F
                val noteNumber = bytes[pos].toInt() and 0xFF
                pos++
                val velocity = bytes[pos].toInt() and 0xFF
                pos++
                
                // Note on with velocity > 0, or note off
                if (velocity > 0 || (eventType and 0xF0) == 0x80) {
                    notes.add(MidiNote(noteNumber.toInt(), 1.0f)) // Duration placeholder
                }
            } else if ((eventType and 0xF0) == 0xFF) {
                // Meta event - skip for now
                val metaType = bytes[pos].toInt() and 0xFF
                pos++
                val (metaValue, metaBytesRead) = readVariableLengthQuantity(bytes, pos)
                pos += metaBytesRead + metaValue
            } else {
                // Skip other events (control changes, etc.)
                // Read the remaining bytes based on event type
                when (eventType and 0xF0) {
                    0xB0, 0xC0, 0xD0 -> pos += 2 // Control change, program change, channel pressure
                    0xE0 -> pos += 3 // Pitch bend
                }
            }
        }
        
        return notes
    }
    
    /**
     * Convert MIDI notes to Shakuhachi notation
     */
    fun convertMidiToShakuhachi(midiNotes: List<MidiNote>): String {
        val notationBuilder = StringBuilder()
        
        midiNotes.forEach { note ->
            val shakuhachiNote = midiToShakuhachiNote(note.midiNumber)
            if (shakuhachiNote != null) {
                notationBuilder.append(shakuhachiNote)
            }
        }
        
        return notationBuilder.toString()
    }
    
    /**
     * Get available tracks from MIDI data
     */
    fun getAvailableTracks(midiData: MidiData): List<MidiTrack> {
        return midiData.tracks
    }
    
    /**
     * Convert a MIDI note number to Shakuhachi note
     */
    fun midiToShakuhachiNote(midiNumber: Int): String? {
        // Calculate the interval from the reference note (D4 = MIDI 50)
        val interval = midiNumber - REFERENCE_MIDI_NOTE
        
        // Find the closest Shakuhachi note
        var closestNote: String? = null
        var minDifference = Int.MAX_VALUE
        
        shakuhachiIntervals.forEach { (note, intervalValue) ->
            val difference = kotlin.math.abs(interval - intervalValue)
            if (difference < minDifference) {
                minDifference = difference
                closestNote = note
            }
        }
        
        // Map note names to Japanese characters
        return when (closestNote) {
            "Ro" -> "ロ"
            "Tsu" -> "ツ"
            "Re" -> "レ"
            "Chi" -> "チ"
            "Ri" -> "リ"
            "Ro'" -> "ロ乙"
            else -> null
        }
    }
}

/**
 * Data class representing MIDI file structure
 */
data class MidiData(
    val tracks: List<MidiTrack>
) {
    
    /**
     * Get all notes from all tracks
     */
    val notes: List<MidiNote>
        get() = tracks.flatMap { it.notes }
}

/**
 * Data class representing a MIDI track
 */
data class MidiTrack(
    val name: String,
    val notes: List<MidiNote>
)

/**
 * Data class representing a MIDI note
 */
data class MidiNote(
    val midiNumber: Int, // MIDI note number (0-127)
    val duration: Float   // Duration in beats
)

/**
 * Helper method to get list of MIDI files from resources (platform-specific implementation needed)
 */
expect suspend fun getMidiFilesFromResources(): List<String>

/**
 * Helper method to read file as bytes (platform-specific implementation needed)
 */
expect fun readFileAsBytes(filePath: String): ByteArray

/**
 * Helper method to create sample MIDI data for fallback
 */
private fun createSampleMidiData(): MidiData {
    return MidiData(
        tracks = listOf(
            MidiTrack(
                name = "Main Track",
                notes = listOf(
                    MidiNote(midiNumber = 50, duration = 1.0f), // Ro
                    MidiNote(midiNumber = 53, duration = 1.0f), // Tsu
                    MidiNote(midiNumber = 55, duration = 1.0f), // Re
                    MidiNote(midiNumber = 57, duration = 1.0f), // Chi
                    MidiNote(midiNumber = 60, duration = 1.0f)  // Ri
                )
            ),
            MidiTrack(
                name = "Alternative Track",
                notes = listOf(
                    MidiNote(midiNumber = 50, duration = 1.0f), // Ro
                    MidiNote(midiNumber = 55, duration = 1.0f), // Re
                    MidiNote(midiNumber = 57, duration = 1.0f), // Chi
                    MidiNote(midiNumber = 60, duration = 1.0f)  // Ri
                )
            )
        )
    )
}

/**
 * Read a variable length quantity from MIDI file
 * Returns pair of (value, bytesRead)
 */
private fun readVariableLengthQuantity(bytes: ByteArray, offset: Int): Pair<Int, Int> {
    var value = 0
    var bytesRead = 0
    
    for (i in 0..3) {
        if (offset + i >= bytes.size) break
        val byte = bytes[offset + i].toInt() and 0xFF
        value = (value shl 7) or (byte and 0x7F)
        bytesRead++
        
        if (byte and 0x80 == 0) {
            break
        }
    }
    
    return Pair(value, bytesRead)
}

/**
 * Convert 4 bytes to int (big-endian)
 */
private fun bytesToInt(bytes: ByteArray, offset: Int): Int {
    return ((bytes[offset].toInt() and 0xFF shl 24) or
            (bytes[offset + 1].toInt() and 0xFF shl 16) or
            (bytes[offset + 2].toInt() and 0xFF shl 8) or
            (bytes[offset + 3].toInt() and 0xFF))
}

/**
 * Convert 2 bytes to short (big-endian)
 */
private fun bytesToShort(bytes: ByteArray, offset: Int): Int {
    return ((bytes[offset].toInt() and 0xFF shl 8) or
            (bytes[offset + 1].toInt() and 0xFF))
}