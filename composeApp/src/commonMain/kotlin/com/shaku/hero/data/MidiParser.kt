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

    reader.readInt() // header length
    reader.readShort() // version
    val trackCount = reader.readShort()
    val division = reader.readShort()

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

      if (chunkType != "MTrk") {
        reader.setPosition((chunkHeaderPos + 8 + chunkSize).toInt())
        continue
      }

      val trackParseResult = trackParser.parse(reader.pos, chunkSize.toInt())

      if (trackParseResult.notesByChannel.isEmpty()) {
        continue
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

    val fileName = filePath.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.')
    val finalSongName = NameUtils.cleanName(songName?.takeIf { it.isNotBlank() } ?: fileName) ?: fileName

    return MidiData(tracks, finalSongName)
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
