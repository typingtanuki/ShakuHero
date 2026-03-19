package com.shaku.hero.data

import kotlin.math.round

/**
 * Parses a single MIDI track.
 */
class MidiTrackParser(
  private val reader: MidiByteReader,
  private val division: Int,
) {
  private data class ActiveNote(
    val noteNumber: Int,
    var startTime: Long,
    val velocity: Int,
    var pitchBend: Float = 0f,
    var vibrato: Float = 0f,
    var tremolo: Float = 0f,
    var decay: Float = 0f,
    var expression: Float = 1.0f,
    var brightness: Float = 0.5f,
    var aftertouch: Float = 0f,
    var portamento: Boolean = false,
    var count: Int = 1,
  )

  fun parse(
    offset: Int,
    length: Int,
  ): TrackParseResult {
    reader.setPosition(offset)
    val endPos = offset + length

    val notesByChannel = mutableMapOf<Int, MutableList<MidiNote>>()
    var trackName = ""
    val instrumentNames = mutableMapOf<Int, String?>()
    var tempoBPM: Float? = null
    var timeSignature: TimeSignature = TimeSignature.COMMON_TIME

    var absoluteTime = 0L
    val heldNotesByChannel = mutableMapOf<Int, MutableList<ActiveNote>>()

    val currentPitchBend = mutableMapOf<Int, Float>()
    val currentVibrato = mutableMapOf<Int, Float>()
    val currentTremolo = mutableMapOf<Int, Float>()
    val currentDecay = mutableMapOf<Int, Float>()
    val currentExpression = mutableMapOf<Int, Float>()
    val currentBrightness = mutableMapOf<Int, Float>()
    val currentPortamento = mutableMapOf<Int, Boolean>()

    val tempoChanges = mutableListOf<TempoChange>()
    var currentTempoMicrosecondsPerQuarter = 500_000

    var lastStatusByte = 0

    while (reader.pos < endPos) {
      val deltaValue = reader.readVariableLengthQuantity()
      absoluteTime += deltaValue.toLong()

      if (reader.pos >= endPos) break

      var eventType = reader.readByte()
      if (eventType < 0x80) {
        eventType = lastStatusByte
        reader.skip(-1) // Step back as we reused status
      } else {
        lastStatusByte = eventType
      }

      val channel = eventType and 0x0F
      val type = eventType and 0xF0

      fun finalizeNote(
        active: ActiveNote,
        endTime: Long,
        releaseVelocity: Int,
      ) {
        val durationTicks = endTime - active.startTime
        if (durationTicks <= 0) return

        var tempoForNote = currentTempoMicrosecondsPerQuarter
        for (tempoChange in tempoChanges) {
          if (active.startTime >= tempoChange.tick) {
            tempoForNote = tempoChange.microsecondsPerQuarter
          } else {
            break
          }
        }

        val startTimeMs = (active.startTime * tempoForNote) / (division * 1000)
        val durationMs = (durationTicks * tempoForNote) / (division * 1000)

        val note =
          MidiNote(
            midiNumber = active.noteNumber,
            startTimeMs = startTimeMs,
            durationMs = round(durationMs.toDouble()).toInt(),
            velocity = active.velocity.toFloat() / 127.0f,
            releaseVelocity = releaseVelocity.toFloat() / 127.0f,
            pitchBend = active.pitchBend,
            vibrato = active.vibrato,
            tremolo = active.tremolo,
            decay = active.decay,
            expression = active.expression,
            brightness = active.brightness,
            aftertouch = active.aftertouch,
            portamento = active.portamento,
          )
        notesByChannel.getOrPut(channel) { mutableListOf() }.add(note)
      }

      when (type) {
        0x80, 0x90 -> {
          val noteNumber = reader.readByte()
          val velocity = reader.readByte()
          val heldList = heldNotesByChannel.getOrPut(channel) { mutableListOf() }

          if (type == 0x80 || velocity == 0) {
            val index = heldList.indexOfLast { it.noteNumber == noteNumber }
            if (index != -1) {
              val active = heldList[index]
              active.count--
              if (active.count <= 0) {
                if (index == heldList.size - 1) {
                  // Sounding note
                  finalizeNote(active, absoluteTime, velocity)
                  heldList.removeAt(index)
                  // Resume previous
                  if (heldList.isNotEmpty()) {
                    heldList.last().startTime = absoluteTime
                  }
                } else {
                  // Interrupted note held underneath
                  heldList.removeAt(index)
                }
              }
            }
          } else {
            // Note ON
            if (heldList.isNotEmpty() && heldList.last().noteNumber == noteNumber) {
              // Same note as current sounding one
              heldList.last().count++
            } else {
              // Different note (interruption)
              if (heldList.isNotEmpty()) {
                finalizeNote(heldList.last(), absoluteTime, 0)
              }
              val newActive =
                ActiveNote(
                  noteNumber = noteNumber,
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
              heldList.add(newActive)
            }
          }
        }
        0xF0 -> {
          if (eventType == 0xFF) {
            val metaType = reader.readByte()
            val metaLength = reader.readVariableLengthQuantity()
            val metaStart = reader.pos

            when (metaType) {
              0x01 -> {
                // Text
              }
              0x02 -> {
                // Copyright
                println("Copyright: ${reader.readString(metaLength)}")
              }
              0x03 -> {
                val name = reader.readString(metaLength)
                if (trackName.isEmpty()) trackName = name
              }
              0x04 -> {
                // instrument name
                val name = reader.readString(metaLength)
                if (trackName.isEmpty()) trackName = name
              }
              0x05 -> {
                // Lyrics
              }
              0x06 -> {
                // Marker
              }
              0x51 -> {
                // Tempo
                if (metaLength >= 3) {
                  val b1 = reader.readByte()
                  val b2 = reader.readByte()
                  val b3 = reader.readByte()
                  val microsecondsPerBeat = (b1 shl 16) or (b2 shl 8) or b3
                  currentTempoMicrosecondsPerQuarter = microsecondsPerBeat
                  tempoChanges.add(TempoChange(absoluteTime, microsecondsPerBeat))
                  tempoBPM = 60_000_000.0f / microsecondsPerBeat.toFloat()
                  reader.skip(metaLength - 3)
                } else {
                  reader.skip(metaLength)
                }
              }
              0x58 -> {
                // Time Signature
                if (metaLength >= 4) {
                  val nn = reader.readByte()
                  val dd = reader.readByte()
                  val mm = reader.readByte()
                  reader.skip(metaLength - 3)
                  timeSignature = TimeSignature.fromMidiBytes(nn, dd, mm)
                } else {
                  reader.skip(metaLength)
                }
              }
              else -> reader.skip(metaLength)
            }
            reader.setPosition(metaStart + metaLength)
          } else if (eventType == 0xF0 || eventType == 0xF7) {
            val lengthValue = reader.readVariableLengthQuantity()
            reader.skip(lengthValue)
          }
        }
        0xC0 -> {
          val programNumber = reader.readByte()
          instrumentNames[channel] = MidiInstruments.getOrNull(programNumber)
        }
        0xB0 -> {
          val controller = reader.readByte()
          val value = reader.readByte()
          val floatVal = value.toFloat() / 127f

          when (controller) {
            0x01 -> { // Modulation (Vibrato)
              currentVibrato[channel] = floatVal
              heldNotesByChannel[channel]?.forEach { it.vibrato = floatVal }
            }
            0x07, 0x0B -> { // Volume or Expression
              currentExpression[channel] = floatVal
              heldNotesByChannel[channel]?.forEach { it.expression = floatVal }
            }
            0x41 -> { // Portamento On/Off
              val on = value >= 0x40
              currentPortamento[channel] = on
              heldNotesByChannel[channel]?.forEach { it.portamento = on }
            }
            0x4A -> { // Brightness
              currentBrightness[channel] = floatVal
              heldNotesByChannel[channel]?.forEach { it.brightness = floatVal }
            }
            0x4B -> { // Decay Time
              currentDecay[channel] = floatVal
              heldNotesByChannel[channel]?.forEach { it.decay = floatVal }
            }
            0x5C -> { // Tremolo Level
              currentTremolo[channel] = floatVal
              heldNotesByChannel[channel]?.forEach { it.tremolo = floatVal }
            }
          }
        }
        0xE0 -> {
          val lsb = reader.readByte()
          val msb = reader.readByte()
          val bendValue = (msb shl 7) or lsb
          val semitones = ((bendValue - 8192) / 8192f) * 2f
          currentPitchBend[channel] = semitones
          heldNotesByChannel[channel]?.forEach { it.pitchBend = semitones }
        }
        0xA0 -> {
          val noteNumber = reader.readByte()
          val pressure = reader.readByte()
          heldNotesByChannel[channel]?.filter { it.noteNumber == noteNumber }?.forEach { it.aftertouch = pressure.toFloat() / 127f }
        }
        0xD0 -> {
          val pressure = reader.readByte()
          val floatPress = pressure.toFloat() / 127f
          heldNotesByChannel[channel]?.forEach { it.aftertouch = floatPress }
        }
      }
    }

    return TrackParseResult(
      notesByChannel,
      trackName,
      instrumentNames,
      tempoBPM ?: 120.0f,
      timeSignature,
    )
  }
}
