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

    val headerLength = reader.readInt()
    val format = reader.readShort()
    val trackCount = reader.readShort()
    val division = reader.readShort()

    println("Parsing MIDI: $filePath (Format: $format, Tracks: $trackCount, Division: $division)")

    val tracks = mutableListOf<MidiTrack>()
    var songName: String? = null

    val trackParser = MidiTrackParser(reader, division)

    for (i in 0 until trackCount) {
      if (!reader.hasMore()) {
        println("Reached EOF before reading all tracks (expected $trackCount, at $i)")
        break
      }

      val chunkHeaderPos = reader.pos
      val chunkType = reader.readString(4)
      val chunkSize = reader.readInt().toLong() and 0xFFFFFFFFL

      println("Track $i chunk: $chunkType, Size: $chunkSize")

      if (chunkType != "MTrk") {
        reader.setPosition((chunkHeaderPos + 8 + chunkSize).toInt())
        continue
      }

      val trackParseResult = trackParser.parse(reader.pos, chunkSize.toInt())

      if (trackParseResult.notesByChannel.isEmpty()) {
        println("Track $i ('${trackParseResult.trackName}') contains no valid note sequences.")
      }

      trackParseResult.notesByChannel.forEach { (channel, notes) ->
        val instrumentName = trackParseResult.instrumentNames[channel]
        tracks.add(
          MidiTrack(
            trackParseResult.trackName,
            notes,
            instrumentName,
            trackParseResult.tempoBPM ?: 120.0f,
          ),
        )
      }

      if (i == 0 && !trackParseResult.songName.isNullOrBlank()) {
        songName = trackParseResult.songName
      }

      reader.setPosition((chunkHeaderPos + 8 + chunkSize).toInt())
    }

    if (tracks.isEmpty()) {
      println("No notes found in any track of $filePath")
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
