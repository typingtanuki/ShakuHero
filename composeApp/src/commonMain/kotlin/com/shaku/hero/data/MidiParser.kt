package com.shaku.hero.data

/**
 * MIDI file parser
 */
private data class MidiTrackChunk(
  val offset: Int,
  val length: Int,
)

class UnsupportedMidiFileException(
  message: String,
) : IllegalArgumentException(message)

class MidiParser(
  private val midiResourceReader: MidiResourceReader,
) {
  /**
   * Parse a MIDI file and extract note information
   */
  fun parseMidiFile(
    filePath: String,
    rejectUnsupportedFeatures: Boolean = false,
  ): MidiData {
    val midiBytes = midiResourceReader.readFileAsBytes(filePath)
    val reader = MidiByteReader(midiBytes)

    if (reader.size < 14) {
      throw Exception("Invalid MIDI file: too short")
    }

    // Check MIDI file signature "MThd"
    if (reader.readInt() != 0x4D546864) {
      throw Exception("Invalid MIDI file: wrong signature")
    }

    val headerLength = reader.readInt()
    if (headerLength < 6 || headerLength.toLong() > reader.size - reader.pos) {
      throw Exception("Invalid MIDI file: invalid header length $headerLength")
    }
    val format = reader.readShort()
    val trackCount = reader.readShort()
    val rawDivision = reader.readShort()
    if (format !in 0..2) {
      throw UnsupportedMidiFileException("Unsupported MIDI file format: $format")
    }
    if (trackCount == 0 || (format == 0 && trackCount != 1)) {
      throw IllegalArgumentException("Invalid MIDI file: unsupported track count")
    }
    if (rawDivision == 0) {
      throw IllegalArgumentException("Invalid MIDI file: zero time division")
    }

    // Skip any extra header bytes beyond the standard 6
    if (headerLength > 6) {
      reader.skip(headerLength - 6)
    }

    if (rawDivision and 0x8000 != 0) {
      throw UnsupportedMidiFileException("Unsupported MIDI file: SMPTE time division")
    }
    val division = rawDivision

    val trackChunks = mutableListOf<MidiTrackChunk>()
    while (trackChunks.size < trackCount) {
      if (reader.size - reader.pos < 8) {
        throw Exception("Invalid MIDI file: incomplete chunk header at track ${trackChunks.size}")
      }

      val chunkHeaderPos = reader.pos
      val chunkType = reader.readString(4)
      val chunkSize = reader.readInt().toLong() and 0xFFFFFFFFL
      val chunkDataPos = reader.pos
      if (chunkSize > reader.size - chunkDataPos || chunkSize > Int.MAX_VALUE) {
        throw Exception("Invalid MIDI file: truncated $chunkType chunk")
      }

      if (chunkType == "MTrk") {
        trackChunks.add(MidiTrackChunk(chunkDataPos, chunkSize.toInt()))
      }
      reader.setPosition((chunkDataPos + chunkSize).toInt())
    }

    val trackParser = MidiTrackParser(reader, division)
    val trackMetadata = trackChunks.map { trackChunk -> trackParser.parse(trackChunk.offset, trackChunk.length) }
    if (rejectUnsupportedFeatures) {
      val unsupported =
        trackMetadata
          .flatMapIndexed { index, track ->
            track.unsupportedFeatures.map { "track ${index + 1}: $it" }
          }.distinct()
      if (unsupported.isNotEmpty()) {
        throw UnsupportedMidiFileException(
          "Unsupported MIDI features in '$filePath': ${unsupported.joinToString(", ")}",
        )
      }
    }
    val fileTempoChanges = if (format == 2) emptyList() else trackMetadata.flatMap { it.tempoChanges }.sortedBy { it.tick }
    val fileTimeSignatureChanges =
      if (format == 2) emptyList() else trackMetadata.flatMap { it.timeSignatureChanges }.sortedBy { it.tick }
    val tracks = mutableListOf<MidiTrack>()

    for (index in trackChunks.indices) {
      val trackChunk = trackChunks[index]
      val trackParseResult =
        trackParser.parse(
          trackChunk.offset,
          trackChunk.length,
          fileTempoChanges.ifEmpty { null },
          fileTimeSignatureChanges.ifEmpty { null },
        )
      if (trackParseResult.notesByChannel.isEmpty()) continue

      trackParseResult.notesByChannel.forEach { (channel, notes) ->
        val instrumentName = trackParseResult.instrumentNames[channel]
        tracks.add(
          MidiTrack(
            name = trackParseResult.trackName,
            notes = notes,
            instrumentName = instrumentName,
            tempoBPM = trackParseResult.tempoBPM ?: 120.0f,
            timeSignature = trackParseResult.timeSignature,
            tempoChanges = trackParseResult.tempoChanges,
            timeSignatureChanges = trackParseResult.timeSignatureChanges,
            ticksPerQuarterNote = division,
            sourceTrackIndex = index,
            channel = channel,
          ),
        )
      }
    }

    if (tracks.isEmpty()) {
      println("No notes found in any track of $filePath")
    }

    val fileName =
      filePath.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.')
    val finalSongName = NameUtils.cleanName(fileName) ?: fileName

    return MidiData(tracks, finalSongName, midiBytes.contentFingerprint())
  }

  fun getMidiFilesFromResources(): List<String> = midiResourceReader.getMidiFilesFromResources()

  fun readResourceBytes(filePath: String): ByteArray = midiResourceReader.readFileAsBytes(filePath)
}

private fun ByteArray.contentFingerprint(): String {
  var hash = -3_750_763_034_362_895_579L
  for (byte in this) {
    hash = (hash xor (byte.toLong() and 0xffL)) * 1_099_511_628_211L
  }
  return hash.toULong().toString(16).padStart(16, '0')
}
