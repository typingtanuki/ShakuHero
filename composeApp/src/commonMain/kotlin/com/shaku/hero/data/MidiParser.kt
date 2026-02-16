package com.shaku.hero.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * MIDI file parser for Shakuhachi songs
 *
 * This parser reads MIDI files and converts them to Shakuhachi notation.
 * The reference is a 1.8 shakuhachi (D4 = 293.66 Hz, MIDI note 50).
 */
object MidiParser {
    // General MIDI instrument names (program numbers 0-127)
    private val generalMidiInstruments =
        listOf(
            // PIANO
            "Acoustic Grand", "Bright Acoustic", "Electric Grand", "Honky-Tonk", "Electric Piano 1", "Electric Piano 2", "Harpsichord", "Clavinet",
            // CHROM. PERCUS.
            "Celesta", "Glockenspiel", "Music Box", "Vibraphone", "Marimba", "Xylophone", "Tubular Bells", "Dulcimer",
            // ORGAN
            "Drawbar Organ", "Percussive Organ", "Rock Organ", "Church Organ", "Reed Organ", "Accoridan", "Harmonica", "Tango Accordian",
            // GUITAR
            "Nylon String Guitar", "Steel String Guitar", "Electric Jazz Guitar", "Electric Clean Guitar", "Electric Muted Guitar", "Overdriven Guitar", "Distortion Guitar", "Guitar Harmonics",
            // BASS
            "Acoustic Bass", "Electric Bass(finger)", "Electric Bass(pick)", "Fretless Bass", "Slap Bass 1", "Slap Bass 2", "Synth Bass 1", "Synth Bass 2",
            // SOLO STRINGS
            "Violin", "Viola", "Cello", "Contrabass", "Tremolo Strings", "Pizzicato Strings", "Orchestral Strings", "Timpani",
            // ENSEMBLE
            "String Ensemble 1", "String Ensemble 2", "SynthStrings 1", "SynthStrings 2", "Choir Aahs", "Voice Oohs", "Synth Voice", "Orchestra Hit",
            // BRASS
            "Trumpet", "Trombone", "Tuba", "Muted Trumpet", "French Horn", "Brass Section", "SynthBrass 1", "SynthBrass 2",
            // REED
            "Soprano Sax", "Alto Sax", "Tenor Sax", "Baritone Sax", "Oboe", "English Horn", "Bassoon", "Clarinet",
            // PIPE
            "Piccolo", "Flute", "Recorder", "Pan Flute", "Blown Bottle", "Skakuhachi", "Whistle", "Ocarina",
            // SYNTH LEAD
            "Square Wave", "Saw Wave", "Syn. Calliope", "Chiffer Lead", "Charang", "Solo Vox", "5th Saw Wave", "Bass& Lead",
            // SYNTH PAD
            "Fantasia", "Warm Pad", "Polysynth", "Space Voice", "Bowed Glass", "Metal Pad", "Halo Pad", "Sweep Pad",
            // SYNTH EFFECTS
            "Ice Rain", "Soundtrack", "Crystal", "Atmosphere", "Brightness", "Goblin", "Echo Drops", "Star Theme",
            // ETHNIC
            "Sitar", "Banjo", "Shamisen", "Koto", "Kalimba", "Bagpipe", "Fiddle", "Shanai",
            // PERCUSSIVE
            "Tinkle Bell", "Agogo", "Steel Drums", "Woodblock", "Taiko Drum", "Melodic Tom", "Synth Drum", "Reverse Cymbal",
            // SOUND EFFECTS
            "Guitar Fret Noise", "Breath Noise", "Seashore", "Bird Tweet", "Telephone Ring", "Helicopter", "Applause", "Gunshot",
        )

    // Reference: 1.8 shakuhachi in Otsu register
    private const val REFERENCE_SHAKUHACHI_LENGTH = 1.8f
    private const val REFERENCE_FREQUENCY = 293.66f // D4
    private const val REFERENCE_MIDI_NOTE = 62 // MIDI note for D4

    // Shakuhachi note intervals from the reference (RO)
    private val shakuhachiIntervals =
        mapOf(
            NoteInfo("-", "乙") to -1,
            NoteInfo("ロ", "乙") to 0,
            NoteInfo("ツ", "乙") to 3,
            NoteInfo("レ", "乙") to 5,
            NoteInfo("チ", "乙") to 7,
            NoteInfo("リ", "乙") to 10,
            NoteInfo("ロ", "甲") to 12,
            NoteInfo("ツ", "甲") to 15,
            NoteInfo("レ", "甲") to 17,
            NoteInfo("チ", "甲") to 19,
            NoteInfo("リ", "甲") to 22,
            NoteInfo("ロ", "大甲") to 24,
            NoteInfo("ツ", "大甲") to 27,
            NoteInfo("レ", "大甲") to 29,
            NoteInfo("チ", "大甲") to 31,
            NoteInfo("リ", "大甲") to 34,
            NoteInfo("ロ", "大甲") to 36,
            NoteInfo("-", "大甲") to 37,
        )

    // MIDI note names for reference
    private val midiNoteNames = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

    /**
     * Parse MIDI files from the midi directory and create Shakuhachi songs
     */
    suspend fun loadMidiSongs(): List<ShakuhachiSong> =
        withContext(Dispatchers.Default) {
            // Get MIDI files dynamically from resources
            val midiFiles = getMidiFilesFromResources()

            val songs = mutableListOf<ShakuhachiSong>()

            midiFiles.forEach { fileName ->
                try {
                    // Parse the MIDI file
                    val midiData = parseMidiFile("$fileName.mid")

                    // Determine song name from MIDI metadata or fallback to file name
                    val baseSongName =
                        midiData.songName?.takeIf { it.isNotBlank() }
                            ?: fileName.replace('-', ' ')

                    // Create a song for each track in the MIDI file
                    midiData.tracks.forEachIndexed { trackIndex, track ->
                        // Convert MIDI notes to Shakuhachi notation
                        val shakuhachiNotation = convertMidiToShakuhachi(track.notes)

                        if (!shakuhachiNotation.contains("-") && shakuhachiNotation.isNotEmpty()) {
                            // Create unique ID for this track
                            val trackId =
                                if (midiData.tracks.size > 1) "$fileName-track${trackIndex + 1}" else "midi_$fileName"

                            // Prefer instrument name, then track name, then fallback
                            val trackLabel =
                                when {
                                    track.instrumentName != null && track.instrumentName.isNotBlank() ->
                                        track.instrumentName
                                    track.name.isNotBlank() ->
                                        track.name.replace('-', ' ')
                                    else ->
                                        "Track ${trackIndex + 1}"
                                }

                            // Compose the title: Song name + track label if multiple tracks
                            val title =
                                if (midiData.tracks.size > 1) {
                                    "$baseSongName - $trackLabel"
                                } else {
                                    baseSongName
                                }

                            // Create song object for this track
                            val song =
                                ShakuhachiSong(
                                    id = "midi_$trackId",
                                    title = title,
                                    description = "MIDI song: $fileName",
                                    notation = shakuhachiNotation,
                                    difficulty = 2, // Default difficulty for MIDI songs
                                    traditional = true,
                                    composer = null,
                                )

                            songs.add(song)
                        } else {
                            println("Skipping track '${track.name}' in file '$fileName' due to invalid notation: $shakuhachiNotation")
                        }
                    }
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

            // Check MIDI file signature
            if (!isValidMidiSignature(midiBytes)) {
                throw Exception("Invalid MIDI file: wrong signature")
            }

            // Parse MIDI header chunk
            val headerChunkSize = bytesToInt(midiBytes, 4)
            val formatType = bytesToShort(midiBytes, 8)
            val trackCount = bytesToShort(midiBytes, 10)
            val division = bytesToShort(midiBytes, 12)

            // Parse tracks
            val tracks = mutableListOf<MidiTrack>()
            var offset = 14

            var songName: String? = null

            for (i in 0 until trackCount) {
                if (offset >= midiBytes.size) {
                    break
                }

                val chunkType = midiBytes.copyOfRange(offset, offset + 4).decodeToString()
                val chunkSize = bytesToInt(midiBytes, offset + 4)

                // Skip non-MTrk chunks
                if (chunkType != "MTrk") {
                    offset += 8 + chunkSize
                    continue
                }

                val trackParseResult = parseTrackEventsWithInstrument(midiBytes, offset + 8, chunkSize)
                // Use extracted track name if available, otherwise use default
                val finalTrackName = if (trackParseResult.trackName.isNotBlank()) trackParseResult.trackName else "Track ${i + 1}"
                tracks.add(MidiTrack(finalTrackName, trackParseResult.notes, trackParseResult.instrumentName))

                if (i == 0 && trackParseResult.songName != null && trackParseResult.songName.isNotBlank()) {
                    songName = trackParseResult.songName
                }

                offset += 8 + chunkSize
            }

            return MidiData(tracks, songName)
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
     * Parse MIDI track events and extract notes, metadata, and instrument name
     */
    private data class TrackParseResult(
        val notes: List<MidiNote>,
        val trackName: String,
        val instrumentName: String?,
        val songName: String?,
    )

    private fun parseTrackEventsWithInstrument(
        bytes: ByteArray,
        offset: Int,
        length: Int,
    ): TrackParseResult {
        val notes = mutableListOf<MidiNote>()
        var pos = offset
        var trackName = ""
        var instrumentName: String? = null
        var songName: String? = null
        var programNumber: Int? = null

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
                    notes.add(MidiNote(noteNumber, 1.0f)) // Duration placeholder
                }
            } else if ((eventType and 0xF0) == 0xFF) {
                // Meta event - extract metadata
                val metaType = bytes[pos].toInt() and 0xFF
                pos++
                val (metaValue, metaBytesRead) = readVariableLengthQuantity(bytes, pos)

                when (metaType) {
                    0x03 -> { // Track name meta event
                        val name = bytes.copyOfRange(pos + metaBytesRead, pos + metaBytesRead + metaValue).decodeToString()
                        if (trackName.isEmpty()) {
                            trackName = name
                        }
                        if (songName == null) {
                            songName = name
                        }
                    }

                    0x01 -> { // Text event - could contain song title
                        val text = bytes.copyOfRange(pos + metaBytesRead, pos + metaBytesRead + metaValue).decodeToString()
                        if (trackName.isEmpty()) {
                            trackName = text
                        }
                        if (songName == null) {
                            songName = text
                        }
                    }
                }

                pos += metaBytesRead + metaValue
            } else if ((eventType and 0xF0) == 0xC0) {
                // Program change event (instrument)
                programNumber = bytes[pos].toInt() and 0xFF
                instrumentName = generalMidiInstruments.getOrNull(programNumber)
                pos++
            } else {
                // Skip other events (control changes, etc.)
                // Read the remaining bytes based on event type
                when (eventType and 0xF0) {
                    0xB0, 0xD0 -> pos += 2 // Control change, channel pressure
                    0xE0 -> pos += 3 // Pitch bend
                }
            }
        }

        return TrackParseResult(notes, trackName, instrumentName, songName)
    }

    /**
     * Convert MIDI notes to Shakuhachi notation
     */
    fun convertMidiToShakuhachi(midiNotes: List<MidiNote>): String {
        val notationBuilder = StringBuilder()

        var lowest = midiNotes[0].midiNumber
        var highest = midiNotes[0].midiNumber

        midiNotes.forEach { note ->
            if (note.midiNumber < lowest) lowest = note.midiNumber
            if (note.midiNumber > highest) highest = note.midiNumber
        }

        if (highest - lowest > 36) {
            println(
                "Warning: MIDI notes range from $lowest to $highest, which exceeds the 3 octave range of the Shakuhachi. Some notes may not be accurately represented.",
            )
            return "-"
        }

        midiNotes.forEach { note ->
            val shakuhachiNote = midiToShakuhachiNote(note.midiNumber, lowest)
            notationBuilder.append(shakuhachiNote.note)
            notationBuilder.append(shakuhachiNote.register)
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
    fun midiToShakuhachiNote(
        midiNumber: Int,
        reference: Int,
    ): NoteInfo {
        // Calculate the interval from the reference note (D4 = MIDI 50)
        val interval = midiNumber - reference

        // Find the closest Shakuhachi note
        var closestNote: NoteInfo? = null
        var minDifference = Int.MAX_VALUE

        shakuhachiIntervals.forEach { (note, intervalValue) ->
            val difference = kotlin.math.abs(interval - intervalValue)
            if (difference < minDifference) {
                minDifference = difference
                closestNote = note
            }
        }

        val foundNote: NoteInfo? = closestNote
        if (foundNote == null) {
            throw Exception("No matching Shakuhachi note found for MIDI note $midiNumber (interval $interval)")
        }

        if (foundNote.note === "-") {
            println(
                "Warning: MIDI note $midiNumber (interval $interval) does not correspond to a valid Shakuhachi note. Mapped to '-' (rest).",
            )
        }
        // Map note names to Japanese characters
        return foundNote
    }
}

data class NoteInfo(
    val note: String,
    val register: String,
)

/**
 * Data class representing MIDI file structure
 */
data class MidiData(
    val tracks: List<MidiTrack>,
    val songName: String? = null,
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
    val notes: List<MidiNote>,
    val instrumentName: String? = null,
)

/**
 * Data class representing a MIDI note
 */
data class MidiNote(
    val midiNumber: Int, // MIDI note number (0-127)
    val duration: Float, // Duration in beats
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
        tracks =
            listOf(
                MidiTrack(
                    name = "Main Track",
                    notes =
                        listOf(
                            MidiNote(midiNumber = 50, duration = 1.0f), // Ro
                            MidiNote(midiNumber = 53, duration = 1.0f), // Tsu
                            MidiNote(midiNumber = 55, duration = 1.0f), // Re
                            MidiNote(midiNumber = 57, duration = 1.0f), // Chi
                            MidiNote(midiNumber = 60, duration = 1.0f), // Ri
                        ),
                ),
                MidiTrack(
                    name = "Alternative Track",
                    notes =
                        listOf(
                            MidiNote(midiNumber = 50, duration = 1.0f), // Ro
                            MidiNote(midiNumber = 55, duration = 1.0f), // Re
                            MidiNote(midiNumber = 57, duration = 1.0f), // Chi
                            MidiNote(midiNumber = 60, duration = 1.0f), // Ri
                        ),
                ),
            ),
    )
}

/**
 * Read a variable length quantity from MIDI file
 * Returns pair of (value, bytesRead)
 */
private fun readVariableLengthQuantity(
    bytes: ByteArray,
    offset: Int,
): Pair<Int, Int> {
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
private fun bytesToInt(
    bytes: ByteArray,
    offset: Int,
): Int {
    return (
        (bytes[offset].toInt() and 0xFF shl 24) or
            (bytes[offset + 1].toInt() and 0xFF shl 16) or
            (bytes[offset + 2].toInt() and 0xFF shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    )
}

/**
 * Convert 2 bytes to short (big-endian)
 */
private fun bytesToShort(
    bytes: ByteArray,
    offset: Int,
): Int {
    return (
        (bytes[offset].toInt() and 0xFF shl 8) or
            (bytes[offset + 1].toInt() and 0xFF)
    )
}
