package com.shaku.hero.data

/**
 * MIDI file parser
 */
object MidiParser {
    /**
     * Parse a MIDI file and extract note information
     */
    fun parseMidiFile(filePath: String): MidiData {
        val midiBytes = readFileAsBytes(filePath)
        val reader = MidiByteReader(midiBytes)

        if (reader.size < 14) {
            throw Exception("Invalid MIDI file: too short")
        }

        // Check MIDI file signature "MThd"
        if (reader.readInt() != 0x4D546864) {
            throw Exception("Invalid MIDI file: wrong signature")
        }

        reader.readInt() // header length, usually 6
        reader.readShort() // format
        val trackCount = reader.readShort()
        val division = reader.readShort()

        val tracks = mutableListOf<MidiTrack>()
        var songName: String? = null

        val trackParser = MidiTrackParser(reader, division)

        for (i in 0 until trackCount) {
            if (!reader.hasMore()) break

            val chunkType = reader.readString(4)
            val chunkSize = reader.readInt()

            if (chunkType != "MTrk") {
                reader.skip(chunkSize)
                continue
            }

            val trackParseResult = trackParser.parse(reader.pos, chunkSize)

            trackParseResult.notesByChannel.forEach { (channel, notes) ->
                val instrumentName = trackParseResult.instrumentNames[channel]
                tracks.add(
                    MidiTrack(
                        trackParseResult.trackName,
                        notes,
                        instrumentName,
                        trackParseResult.tempoBPM ?: 120.0f
                    )
                )
            }

            if (i == 0 && !trackParseResult.songName.isNullOrBlank()) {
                songName = trackParseResult.songName
            }

            reader.setPosition(reader.pos + chunkSize)
        }

        return MidiData(tracks, songName)
    }
}

/**
 * Helper method to get list of MIDI files from resources
 */
expect fun getMidiFilesFromResources(): List<String>

/**
 * Helper method to read file as bytes
 */
expect fun readFileAsBytes(filePath: String): ByteArray
