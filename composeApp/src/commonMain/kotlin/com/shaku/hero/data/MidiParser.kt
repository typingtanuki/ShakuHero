package com.shaku.hero.data

import kotlin.math.round

/**
 * MIDI file parser
 */
object MidiParser {
    /**
     * Parse a MIDI file and extract note information
     */
    fun parseMidiFile(filePath: String): MidiData {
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

            val trackParseResult = parseTrackEventsWithInstrument(midiBytes, offset + 8, chunkSize, division)
            // Use extracted track name if available, otherwise use default
            val finalTrackName =
                if (trackParseResult.trackName.isNotBlank()) trackParseResult.trackName else "Track ${i + 1}"

            // Split notes by channel to create separate tracks for each instrument/channel
            trackParseResult.notesByChannel.forEach { (channel, notes) ->
                val instrumentName = trackParseResult.instrumentNames[channel]
                val channelTrackName =
                    if (trackParseResult.notesByChannel.size > 1) {
                        "$finalTrackName - Channel $channel"
                    } else {
                        finalTrackName
                    }
                tracks.add(MidiTrack(channelTrackName, notes, instrumentName, trackParseResult.tempoBPM ?: 120.0f))
            }

            if (i == 0 && trackParseResult.songName != null && trackParseResult.songName.isNotBlank()) {
                songName = trackParseResult.songName
            }

            offset += 8 + chunkSize
        }

        return MidiData(tracks.sortedBy { it.name }, songName)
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
        val tempoBPM: Float?, // Tempo in beats per minute (from meta events)
    )

    private fun parseTrackEventsWithInstrument(
        bytes: ByteArray,
        offset: Int,
        length: Int,
        division: Int,
    ): TrackParseResult {
        val notesByChannel = mutableMapOf<Int, MutableList<MidiNote>>()
        var pos = offset
        var trackName = ""
        var instrumentNames = mutableMapOf<Int, String?>()
        var songName: String? = null
        var programNumber: Int? = null
        var tempoBPM: Float? = null // Default tempo (120 BPM)

        // Track absolute time position in ticks
        var absoluteTime = 0L

        // Map to store note-on events that need matching note-off
        val activeNotes =
            mutableMapOf<Pair<Int, Int>, Pair<Long, Int>>() // (channel, noteNumber) -> (startTimeTicks, velocity)

        // Track tempo changes: List of Pair(absoluteTick, tempoMicrosecondsPerQuarter)
        val tempoChanges = mutableListOf<Pair<Long, Int>>()
        var currentTempoMicrosecondsPerQuarter = 500_000 // Default tempo (120 BPM)

        var lastStatusByte = 0

        while (pos < offset + length) {
            // Read MIDI event delta time (variable length quantity)
            val deltaTime = readVariableLengthQuantity(bytes, pos)
            val deltaValue = deltaTime.first
            pos += deltaTime.second

            // Update absolute time position
            absoluteTime += deltaValue.toLong()

            if (pos >= offset + length) break

            var eventType = bytes[pos].toInt() and 0xFF
            if (eventType < 0x80) {
                // Running status: reuse last status byte
                eventType = lastStatusByte
            } else {
                // New status byte
                lastStatusByte = eventType
                pos++
            }

            // Debug logging
            // Uncomment the following line for debugging
            // println("EventType: ${eventType.toString(16)}, AbsoluteTime: $absoluteTime, Pos: $pos")

            // Handle note on/off events
            if ((eventType and 0xF0) == 0x80 || (eventType and 0xF0) == 0x90) {
                val channel = eventType and 0x0F
                val noteNumber = bytes[pos].toInt() and 0xFF
                pos++
                val velocity = bytes[pos].toInt() and 0xFF
                pos++

                val noteKey = Pair(channel, noteNumber)

                if ((eventType and 0xF0) == 0x80 || velocity == 0) {
                    // Note off event - calculate duration for active note
                    if (activeNotes.containsKey(noteKey)) {
                        val (startTime, startVelocity) = activeNotes[noteKey]!!
                        val durationTicks = absoluteTime - startTime

                        // Find the tempo active at the note-on tick
                        var tempoForNote = currentTempoMicrosecondsPerQuarter
                        for ((tick, tempo) in tempoChanges) {
                            if (startTime >= tick) {
                                tempoForNote = tempo
                            } else {
                                break
                            }
                        }

                        // Convert ticks to ms: ms = (ticks * tempo) / (division * 1000)
                        val startTimeMs = (startTime * tempoForNote) / (division * 1000)
                        val durationMs = (durationTicks * tempoForNote) / (division * 1000)

                        val note =
                            MidiNote(
                                midiNumber = noteNumber,
                                startTimeMs = startTimeMs,
                                durationMs = round(durationMs.toDouble()).toInt(),
                                velocity = startVelocity.toFloat() / 127.0f,
                            )

                        // Add note to the appropriate channel
                        if (!notesByChannel.containsKey(channel)) {
                            notesByChannel[channel] = mutableListOf()
                        }
                        notesByChannel[channel]?.add(note)

                        activeNotes.remove(noteKey)
                    }
                } else {
                    // Note on event - store for later matching with note off
                    activeNotes[noteKey] = Pair(absoluteTime, velocity)
                    // Debug logging
                    // Uncomment the following line for debugging
                    // println("NoteOn: channel=$channel note=$noteNumber time=$absoluteTime velocity=$velocity")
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

                    0x51 -> { // Tempo meta event (microseconds per quarter note)
                        val microsecondsPerBeat = bytesToInt(bytes, pos + metaBytesRead)
                        currentTempoMicrosecondsPerQuarter = microsecondsPerBeat
                        tempoChanges.add(Pair(absoluteTime, microsecondsPerBeat))
                        tempoBPM = 60_000_000.0f / microsecondsPerBeat.toFloat()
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

        // Default tempo if not specified in meta events (120 BPM is standard)
        val finalTempoBPM = tempoBPM ?: 120.0f

        return TrackParseResult(notesByChannel, trackName, instrumentNames, songName, finalTempoBPM)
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
expect fun getMidiFilesFromResources(): List<String>

/**
 * Helper method to read file as bytes (platform-specific implementation needed)
 */
expect fun readFileAsBytes(filePath: String): ByteArray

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
