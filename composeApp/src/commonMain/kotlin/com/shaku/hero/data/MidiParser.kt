package com.shaku.hero.data

/**
 * MIDI file parser
 */
object MidiParser {
    /**
     * Parse a MIDI file and extract note information
     */
    fun parseMidiFile(filePath: String): MidiData {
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
                val finalTrackName =
                    if (trackParseResult.trackName.isNotBlank()) trackParseResult.trackName else "Track ${i + 1}"
                
                // Split notes by channel to create separate tracks for each instrument/channel
                trackParseResult.notesByChannel.forEach { (channel, notes) ->
                    val instrumentName = trackParseResult.instrumentNames[channel]
                    val channelTrackName = if (trackParseResult.notesByChannel.size > 1) {
                        "$finalTrackName - Channel $channel"
                    } else {
                        finalTrackName
                    }
                    tracks.add(MidiTrack(channelTrackName, notes, instrumentName))
                }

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
        val notesByChannel: Map<Int, List<MidiNote>>, // channel -> notes
        val trackName: String,
        val instrumentNames: Map<Int, String?>, // channel -> instrument name
        val songName: String?,
    )

    private fun parseTrackEventsWithInstrument(
        bytes: ByteArray,
        offset: Int,
        length: Int,
    ): TrackParseResult {
        val notesByChannel = mutableMapOf<Int, MutableList<MidiNote>>()
        var pos = offset
        var trackName = ""
        var instrumentNames = mutableMapOf<Int, String?>()
        var songName: String? = null
        var programNumber: Int? = null

        // Track absolute time position in ticks
        var absoluteTime = 0L

        // Map to store note-on events that need matching note-off
        val activeNotes = mutableMapOf<Int, Pair<Long, Int>>() // noteNumber -> (startTime, velocity)

        while (pos < offset + length) {
            // Read MIDI event delta time (variable length quantity)
            val deltaTime = readVariableLengthQuantity(bytes, pos)
            val deltaValue = deltaTime.first
            pos += deltaTime.second

            // Update absolute time position
            absoluteTime += deltaValue.toLong()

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

                if ((eventType and 0xF0) == 0x80 || velocity == 0) {
                    // Note off event - calculate duration for active note
                    if (activeNotes.containsKey(noteNumber)) {
                        val (startTime, startVelocity) = activeNotes[noteNumber]!!
                        val durationTicks = absoluteTime - startTime

                        // Convert ticks to beats based on division
                        // For now, assume division is in ticks per quarter note
                        // We'll calculate this properly later
                        val note = MidiNote(
                            midiNumber = noteNumber,
                            startTime = startTime,
                            duration = durationTicks.toFloat(),
                            velocity = startVelocity.toFloat() / 127.0f,
                        )
                        
                        // Add note to the appropriate channel
                        if (!notesByChannel.containsKey(channel)) {
                            notesByChannel[channel] = mutableListOf()
                        }
                        notesByChannel[channel]?.add(note)
                        
                        activeNotes.remove(noteNumber)
                    }
                } else {
                    // Note on event - store for later matching with note off
                    activeNotes[noteNumber] = Pair(absoluteTime, velocity)
                }
            } else if ((eventType and 0xF0) == 0xFF) {
                // Meta event - extract metadata
                val metaType = bytes[pos].toInt() and 0xFF
                pos++
                val (metaValue, metaBytesRead) = readVariableLengthQuantity(bytes, pos)

                when (metaType) {
                    0x03 -> { // Track name meta event
                        val name =
                            bytes.copyOfRange(pos + metaBytesRead, pos + metaBytesRead + metaValue).decodeToString()
                        if (trackName.isEmpty()) {
                            trackName = name
                        }
                        if (songName == null) {
                            songName = name
                        }
                    }

                    0x01 -> { // Text event - could contain song title
                        val text =
                            bytes.copyOfRange(pos + metaBytesRead, pos + metaBytesRead + metaValue).decodeToString()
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
                val channel = eventType and 0x0F
                programNumber = bytes[pos].toInt() and 0xFF
                instrumentNames[channel] = MidiInstruments.getOrNull(programNumber)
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

        return TrackParseResult(notesByChannel, trackName, instrumentNames, songName)
    }

    /**
     * Get available tracks from MIDI data
     */
    fun getAvailableTracks(midiData: MidiData): List<MidiTrack> {
        return midiData.tracks
    }
}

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
                            MidiNote(midiNumber = 50, startTime = 0L, duration = 1.0f), // Ro
                            MidiNote(midiNumber = 53, startTime = 200L, duration = 1.0f), // Tsu
                            MidiNote(midiNumber = 55, startTime = 400L, duration = 1.0f), // Re
                            MidiNote(midiNumber = 57, startTime = 600L, duration = 1.0f), // Chi
                            MidiNote(midiNumber = 60, startTime = 800L, duration = 1.0f), // Ri
                        ),
                ),
                MidiTrack(
                    name = "Alternative Track",
                    notes =
                        listOf(
                            MidiNote(midiNumber = 50, startTime = 0L, duration = 1.0f), // Ro
                            MidiNote(midiNumber = 55, startTime = 200L, duration = 1.0f), // Re
                            MidiNote(midiNumber = 57, startTime = 400L, duration = 1.0f), // Chi
                            MidiNote(midiNumber = 60, startTime = 600L, duration = 1.0f), // Ri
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
