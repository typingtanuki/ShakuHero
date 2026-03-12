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
        println("Skipping chunk $chunkType")
        offset += 8 + chunkSize
        continue
      }

      val trackParseResult =
        parseTrackEventsWithInstrument(midiBytes, offset + 8, chunkSize, division)

      // Split notes by channel to create separate tracks for each instrument/channel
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

      // Metadata song name often resides in the first track (Sequence/Track Name or Text event)
      if (i == 0 && !trackParseResult.songName.isNullOrBlank()) {
        songName = trackParseResult.songName
      }

      offset += 8 + chunkSize
    }

    return MidiData(tracks, songName)
  }

  /**
   * Check if the file has valid MIDI signature (MThd)
   */
  private fun isValidMidiSignature(bytes: ByteArray): Boolean =
    bytes.size >= 4 &&
      bytes[0] == 'M'.code.toByte() &&
      bytes[1] == 'T'.code.toByte() &&
      bytes[2] == 'h'.code.toByte() &&
      bytes[3] == 'd'.code.toByte()

  /**
   * Parse MIDI track events and extract notes, metadata, and instrument name
   */
  private data class TrackParseResult(
    val notesByChannel: Map<Int, List<MidiNote>>,
    val trackName: String,
    // channel -> instrument name
    val instrumentNames: Map<Int, String?>,
    val songName: String?,
    // Tempo in beats per minute (from meta events)
    val tempoBPM: Float?,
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
    val instrumentNames = mutableMapOf<Int, String?>()
    var songName: String? = null
    var tempoBPM: Float? = null // Default tempo (120 BPM)

    // Track absolute time position in ticks
    var absoluteTime = 0L

    // Map to store note-on events that need matching note-off
    data class ActiveNote(
      val startTime: Long,
      val velocity: Int,
      var pitchBend: Float = 0f,
      var vibrato: Float = 0f,
      var tremolo: Float = 0f,
      var decay: Float = 0f,
      var expression: Float = 1.0f,
      var brightness: Float = 0.5f,
      var aftertouch: Float = 0f,
      var portamento: Boolean = false,
    )

    val activeNotes = mutableMapOf<Pair<Int, Int>, ActiveNote>()

    val currentPitchBend = mutableMapOf<Int, Float>()
    val currentVibrato = mutableMapOf<Int, Float>()
    val currentTremolo = mutableMapOf<Int, Float>()
    val currentDecay = mutableMapOf<Int, Float>()
    val currentExpression = mutableMapOf<Int, Float>()
    val currentBrightness = mutableMapOf<Int, Float>()
    val currentPortamento = mutableMapOf<Int, Boolean>()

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

      val channel = eventType and 0x0F

      // Handle note on/off events
      if ((eventType and 0xF0) == 0x80 || (eventType and 0xF0) == 0x90) {
        val noteNumber = bytes[pos].toInt() and 0xFF
        pos++
        val velocity = bytes[pos].toInt() and 0xFF
        pos++

        val noteKey = Pair(channel, noteNumber)

        if ((eventType and 0xF0) == 0x80 || velocity == 0) {
          println("Note off channel=$channel note=$noteNumber time=$absoluteTime key=$noteKey")

          // Note off event - calculate duration for active note
          if (activeNotes.containsKey(noteKey)) {
            val active = activeNotes[noteKey]!!
            val durationTicks = absoluteTime - active.startTime

            // Find the tempo active at the note-on tick
            var tempoForNote = currentTempoMicrosecondsPerQuarter
            for ((tick, tempo) in tempoChanges) {
              if (active.startTime >= tick) {
                tempoForNote = tempo
              } else {
                break
              }
            }

            // Convert ticks to ms: ms = (ticks * tempo) / (division * 1000)
            val startTimeMs = (active.startTime * tempoForNote) / (division * 1000)
            val durationMs = (durationTicks * tempoForNote) / (division * 1000)

            val note =
              MidiNote(
                midiNumber = noteNumber,
                startTimeMs = startTimeMs,
                durationMs = round(durationMs.toDouble()).toInt(),
                velocity = active.velocity.toFloat() / 127.0f,
                releaseVelocity = velocity.toFloat() / 127.0f,
                pitchBend = active.pitchBend,
                vibrato = active.vibrato,
                tremolo = active.tremolo,
                decay = active.decay,
                expression = active.expression,
                brightness = active.brightness,
                aftertouch = active.aftertouch,
                portamento = active.portamento,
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
          println("Note on channel=$channel note=$noteNumber time=$absoluteTime key=$noteKey")

          activeNotes[noteKey] =
            ActiveNote(
              startTime = absoluteTime,
              velocity = velocity,
              pitchBend = currentPitchBend[channel] ?: 0f,
              vibrato = currentVibrato[channel] ?: 0f,
              tremolo = currentTremolo[channel] ?: 0f,
              decay = currentDecay[channel] ?: 0f,
              expression = currentExpression[channel] ?: 1.0f,
              brightness = currentBrightness[channel] ?: 0.5f,
              portamento = currentPortamento[channel] ?: false,
            )
        }
      } else if (eventType == 0xFF) {
        // Meta event - extract metadata
        val metaType = bytes[pos].toInt() and 0xFF
        pos++
        val (metaValue, metaBytesRead) = readVariableLengthQuantity(bytes, pos)

        when (metaType) {
          0x03 -> { // Track name meta event
            val name =
              bytes.copyOfRange(pos + metaBytesRead, pos + metaBytesRead + metaValue)
                .decodeToString()
            if (trackName.isEmpty()) {
              trackName = name
            }
            if (songName == null) {
              songName = name
            }
          }

          0x04 -> { // Instrument name meta event
            val name =
              bytes.copyOfRange(pos + metaBytesRead, pos + metaBytesRead + metaValue)
                .decodeToString()
            if (trackName.isEmpty()) {
              trackName = name
            }
          }

          0x01 -> { // Text event - could contain song title
            val text =
              bytes.copyOfRange(pos + metaBytesRead, pos + metaBytesRead + metaValue)
                .decodeToString()
            if (trackName.isEmpty()) {
              trackName = text
            }
            if (songName == null) {
              songName = text
            }
          }

          0x51 -> { // Tempo meta event (microseconds per quarter note)
            if (metaValue >= 3) {
              val microsecondsPerBeat = (
                (bytes[pos + metaBytesRead].toInt() and 0xFF shl 16) or
                  (bytes[pos + metaBytesRead + 1].toInt() and 0xFF shl 8) or
                  (bytes[pos + metaBytesRead + 2].toInt() and 0xFF)
                )
              currentTempoMicrosecondsPerQuarter = microsecondsPerBeat
              tempoChanges.add(Pair(absoluteTime, microsecondsPerBeat))
              tempoBPM = 60_000_000.0f / microsecondsPerBeat.toFloat()
            }
          }

          0x54 -> { // Portamento Control
          }
          0x2F -> { // End of track
          }
          else -> {
            println("MIDI Metadata - unknown 0x${Integer.toHexString(metaType)} = $metaValue")
          }
        }

        pos += metaBytesRead + metaValue
      } else if ((eventType and 0xF0) == 0xC0) {
        // Program change event (instrument)
        val programNumber = bytes[pos].toInt() and 0xFF
        instrumentNames[channel] = MidiInstruments.getOrNull(programNumber)
        pos++
      } else if ((eventType and 0xF0) == 0xB0) {
        // Control change
        val controller = bytes[pos].toInt() and 0xFF
        pos++
        val value = bytes[pos].toInt() and 0xFF
        pos++

        when (controller) {
          1 -> { // Modulation (Vibrato)
            val vibrato = value.toFloat() / 127f
            currentVibrato[channel] = vibrato
            activeNotes.filter { it.key.first == channel }.forEach { it.value.vibrato = vibrato }
          }

          7, 11 -> { // Main Volume or Expression
            val expr = value.toFloat() / 127f
            currentExpression[channel] = expr
            activeNotes.filter { it.key.first == channel }.forEach { it.value.expression = expr }
          }

          65 -> { // Portamento On/Off
            val on = value >= 64
            currentPortamento[channel] = on
            activeNotes.filter { it.key.first == channel }.forEach { it.value.portamento = on }
          }

          74 -> { // Brightness
            val bright = value.toFloat() / 127f
            currentBrightness[channel] = bright
            activeNotes.filter { it.key.first == channel }.forEach { it.value.brightness = bright }
          }

          75 -> { // Decay Time
            val decay = value.toFloat() / 127f
            currentDecay[channel] = decay
            activeNotes.filter { it.key.first == channel }.forEach { it.value.decay = decay }
          }

          92 -> { // Tremolo Level
            val tremolo = value.toFloat() / 127f
            currentTremolo[channel] = tremolo
            activeNotes.filter { it.key.first == channel }.forEach { it.value.tremolo = tremolo }
          }

          else -> {
            println("Midi control change - unknown $controller")
          }
        }
      } else if ((eventType and 0xF0) == 0xE0) {
        // Pitch bend
        val lsb = bytes[pos].toInt() and 0xFF
        pos++
        val msb = bytes[pos].toInt() and 0xFF
        pos++
        val bendValue = (msb shl 7) or lsb
        val semitones = ((bendValue - 8192) / 8192f) * 2f
        currentPitchBend[channel] = semitones
        activeNotes.filter { it.key.first == channel }.forEach { it.value.pitchBend = semitones }
      } else if ((eventType and 0xF0) == 0xA0) {
        // Polyphonic aftertouch
        val noteNumber = bytes[pos].toInt() and 0xFF
        pos++
        val pressure = bytes[pos].toInt() and 0xFF
        pos++
        val noteKey = Pair(channel, noteNumber)
        activeNotes[noteKey]?.aftertouch = pressure.toFloat() / 127f
      } else if ((eventType and 0xF0) == 0xD0) {
        // Channel pressure (Aftertouch)
        val pressure = bytes[pos].toInt() and 0xFF
        pos++
        activeNotes.filter { it.key.first == channel }
          .forEach { it.value.aftertouch = pressure.toFloat() / 127f }
      } else if (eventType == 0xF0 || eventType == 0xF7) {
        println("Midi sysex")
        // SysEx events: status + length + data
        val (lengthValue, lengthBytesRead) = readVariableLengthQuantity(bytes, pos)
        pos += lengthBytesRead + lengthValue
      }else{
        println("Midi unknown event $eventType")
      }
    }

    // Default tempo if not specified in meta events (120 BPM is standard)
    val finalTempoBPM = tempoBPM ?: 120.0f

    return TrackParseResult(notesByChannel, trackName, instrumentNames, songName, finalTempoBPM)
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
): Int =
  (
    (bytes[offset].toInt() and 0xFF shl 24) or
      (bytes[offset + 1].toInt() and 0xFF shl 16) or
      (bytes[offset + 2].toInt() and 0xFF shl 8) or
      (bytes[offset + 3].toInt() and 0xFF)
    )

/**
 * Convert 2 bytes to short (big-endian)
 */
private fun bytesToShort(
  bytes: ByteArray,
  offset: Int,
): Int =
  (
    (bytes[offset].toInt() and 0xFF shl 8) or
      (bytes[offset + 1].toInt() and 0xFF)
    )
