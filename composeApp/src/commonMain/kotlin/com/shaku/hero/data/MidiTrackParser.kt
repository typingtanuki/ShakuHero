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
    var tremoloAmplitude: Float = 0f,
    var decay: Float = 0f,
    var expression: Float = 1.0f,
    var channelVolume: Float = 1.0f,
    var brightness: Float = 0.5f,
    var aftertouch: Float = 0f,
    var portamento: Boolean = false,
    val expressionCurve: MutableList<NoteExpressionPoint> = mutableListOf(),
  )

  fun parse(
    offset: Int,
    length: Int,
    fileTempoChanges: List<TempoChange>? = null,
    fileTimeSignatureChanges: List<MidiMeterChange>? = null,
  ): TrackParseResult {
    require(offset >= 0 && length >= 0 && offset.toLong() + length <= reader.size) { "Invalid MIDI track bounds" }
    val endPos = offset + length
    reader.setLimit(endPos)
    reader.setPosition(offset)

    val notesByChannel = mutableMapOf<Int, MutableList<MidiNote>>()
    var trackName = ""
    val instrumentNames = mutableMapOf<Int, String?>()
    var tempoBPM: Float? = null
    var timeSignature: TimeSignature = TimeSignature.COMMON_TIME
    var absoluteTime = 0L
    val heldNotesByChannel = mutableMapOf<Int, MutableMap<Int, MutableList<ActiveNote>>>()
    val sustainDown = mutableMapOf<Int, Boolean>()
    val sustainedNotes = mutableMapOf<Int, MutableList<Pair<ActiveNote, Int>>>()

    val currentPitchBend = mutableMapOf<Int, Float>()
    val currentVibrato = mutableMapOf<Int, Float>()
    val currentTremoloAmplitude = mutableMapOf<Int, Float>()
    val currentDecay = mutableMapOf<Int, Float>()
    val currentExpression = mutableMapOf<Int, Float>()
    val currentChannelVolume = mutableMapOf<Int, Float>()
    val currentBrightness = mutableMapOf<Int, Float>()
    val currentPortamento = mutableMapOf<Int, Boolean>()

    val tempoChanges = mutableListOf<TempoChange>()
    val localTimeSignatureChanges = mutableListOf<MidiMeterChange>()

    fun recordExpression(
      active: ActiveNote,
      pitchBend: Float? = null,
      vibrato: Float? = null,
      tremoloAmplitude: Float? = null,
      decay: Float? = null,
      expression: Float? = null,
      brightness: Float? = null,
      aftertouch: Float? = null,
      portamento: Boolean? = null,
    ) {
      active.expressionCurve.add(
        NoteExpressionPoint(
          positionInSixteenths = (absoluteTime - active.startTime) * 4.0 / division,
          pitchBend = pitchBend,
          vibrato = vibrato,
          tremoloAmplitude = tremoloAmplitude,
          decay = decay,
          expression = expression,
          brightness = brightness,
          aftertouch = aftertouch,
          portamento = portamento,
        ),
      )
    }

    var lastStatusByte = 0

    fun finalizeNote(
      channel: Int,
      active: ActiveNote,
      endTime: Long,
      releaseVelocity: Int,
    ) {
      val durationTicks = endTime - active.startTime
      if (durationTicks <= 0) return

      val activeTempoChanges = fileTempoChanges ?: tempoChanges
      val startTimeMs = tickToMilliseconds(active.startTime, activeTempoChanges)
      val endTimeMs = tickToMilliseconds(endTime, activeTempoChanges)
      val durationMs = endTimeMs - startTimeMs

      val note =
        MidiNote(
          midiNumber = active.noteNumber,
          startTimeMs = startTimeMs,
          durationMs = round(durationMs.toDouble()).toInt(),
          velocity = active.velocity.toFloat() / 127.0f,
          releaseVelocity = releaseVelocity.toFloat() / 127.0f,
          pitchBend = active.pitchBend,
          vibrato = active.vibrato,
          tremoloAmplitude = active.tremoloAmplitude,
          decay = active.decay,
          expression = active.expressionCurve.firstOrNull()?.expression ?: (active.expression * active.channelVolume),
          brightness = active.brightness,
          aftertouch = active.aftertouch,
          portamento = active.portamento,
          startTimeInSixteenths = active.startTime * 4.0 / division,
          durationInSixteenths = durationTicks * 4.0 / division,
          expressionCurve = active.expressionCurve.sortedBy { it.positionInSixteenths },
        )
      notesByChannel.getOrPut(channel) { mutableListOf() }.add(note)
    }

    while (reader.pos < endPos) {
      val deltaValue = reader.readVariableLengthQuantity()
      absoluteTime += deltaValue.toLong()

      if (reader.pos >= endPos) break

      var eventType = reader.readByte()
      if (eventType < 0x80) {
        if (lastStatusByte in 0x80..0xEF) {
          eventType = lastStatusByte
          reader.setPosition(reader.pos - 1)
        } else {
          continue
        }
      } else {
        lastStatusByte =
          if (eventType in 0x80..0xEF) {
            eventType
          } else {
            0
          }
      }

      val channel = eventType and 0x0F
      val type = eventType and 0xF0

      fun forEachActive(
        channel: Int,
        block: (ActiveNote) -> Unit,
      ) {
        heldNotesByChannel[channel]?.values?.forEach { list ->
          list.forEach(block)
        }
      }

      fun forEachActiveNoteNumber(
        channel: Int,
        noteNumber: Int,
        block: (ActiveNote) -> Unit,
      ) {
        heldNotesByChannel[channel]?.get(noteNumber)?.forEach(block)
      }

      when (type) {
        0x80, 0x90 -> {
          val noteNumber = reader.readByte()
          val velocity = reader.readByte()
          val heldChannel = heldNotesByChannel.getOrPut(channel) { mutableMapOf() }
          val heldList = heldChannel.getOrPut(noteNumber) { mutableListOf() }

          if (type == 0x80 || velocity == 0) {
            if (heldList.isNotEmpty()) {
              val active = heldList.removeAt(heldList.size - 1)
              if (sustainDown[channel] == true) {
                sustainedNotes.getOrPut(channel) { mutableListOf() }.add(active to velocity)
              } else {
                finalizeNote(channel, active, absoluteTime, velocity)
              }
              if (heldList.isEmpty()) {
                heldChannel.remove(noteNumber)
              }
            }
          } else {
            val newActive =
              ActiveNote(
                noteNumber = noteNumber,
                startTime = absoluteTime,
                velocity = velocity,
                pitchBend = currentPitchBend[channel] ?: 0f,
                vibrato = currentVibrato[channel] ?: 0f,
                tremoloAmplitude = currentTremoloAmplitude[channel] ?: 0f,
                decay = currentDecay[channel] ?: 0f,
                expression = currentExpression[channel] ?: 1.0f,
                channelVolume = currentChannelVolume[channel] ?: 1.0f,
                brightness = currentBrightness[channel] ?: 0.5f,
                portamento = currentPortamento[channel] ?: false,
              )
            newActive.expressionCurve.add(
              NoteExpressionPoint(
                positionInSixteenths = 0.0,
                pitchBend = newActive.pitchBend,
                vibrato = newActive.vibrato,
                tremoloAmplitude = newActive.tremoloAmplitude,
                decay = newActive.decay,
                expression = newActive.expression * newActive.channelVolume,
                brightness = newActive.brightness,
                aftertouch = newActive.aftertouch,
                portamento = newActive.portamento,
              ),
            )
            heldList.add(newActive)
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
                  if (microsecondsPerBeat > 0) {
                    tempoChanges.add(TempoChange(absoluteTime, microsecondsPerBeat))
                    tempoBPM = 60_000_000.0f / microsecondsPerBeat.toFloat()
                  }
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
                  reader.readByte()
                  reader.skip(metaLength - 3)
                  timeSignature = TimeSignature.fromMidiBytes(nn, dd)
                  localTimeSignatureChanges.add(MidiMeterChange(absoluteTime, timeSignature))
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
              forEachActive(channel) {
                it.vibrato = floatVal
                recordExpression(it, vibrato = floatVal)
              }
            }

            0x07 -> {
              currentChannelVolume[channel] = floatVal
              forEachActive(channel) {
                it.channelVolume = floatVal
                recordExpression(it, expression = it.expression * floatVal)
              }
            }

            0x0B -> {
              currentExpression[channel] = floatVal
              forEachActive(channel) {
                it.expression = floatVal
                recordExpression(it, expression = it.channelVolume * floatVal)
              }
            }

            0x41 -> { // Portamento On/Off
              val on = value >= 0x40
              currentPortamento[channel] = on
              forEachActive(channel) {
                it.portamento = on
                recordExpression(it, portamento = on)
              }
            }

            0x4A -> { // Brightness
              currentBrightness[channel] = floatVal
              forEachActive(channel) {
                it.brightness = floatVal
                recordExpression(it, brightness = floatVal)
              }
            }

            0x4B -> { // Decay Time
              currentDecay[channel] = floatVal
              forEachActive(channel) {
                it.decay = floatVal
                recordExpression(it, decay = floatVal)
              }
            }

            0x5C -> { // Tremolo Level
              currentTremoloAmplitude[channel] = floatVal
              forEachActive(channel) {
                it.tremoloAmplitude = floatVal
                recordExpression(it, tremoloAmplitude = floatVal)
              }
            }
            0x40 -> {
              val wasDown = sustainDown[channel] == true
              val isDown = value >= 0x40
              sustainDown[channel] = isDown
              if (wasDown && !isDown) {
                sustainedNotes.remove(channel)?.forEach { (active, releaseVelocity) ->
                  finalizeNote(channel, active, absoluteTime, releaseVelocity)
                }
              }
            }
          }
        }

        0xE0 -> {
          val lsb = reader.readByte()
          val msb = reader.readByte()
          val bendValue = (msb shl 7) or lsb
          val semitones = ((bendValue - 8192) / 8192f) * 2f
          currentPitchBend[channel] = semitones
          forEachActive(channel) {
            it.pitchBend = semitones
            recordExpression(it, pitchBend = semitones)
          }
        }

        0xA0 -> {
          val noteNumber = reader.readByte()
          val pressure = reader.readByte()
          val aftertouch = pressure.toFloat() / 127f
          forEachActiveNoteNumber(channel, noteNumber) {
            it.aftertouch = aftertouch
            recordExpression(it, aftertouch = aftertouch)
          }
        }

        0xD0 -> {
          val pressure = reader.readByte()
          val floatPress = pressure.toFloat() / 127f
          forEachActive(channel) {
            it.aftertouch = floatPress
            recordExpression(it, aftertouch = floatPress)
          }
        }
      }
    }

    heldNotesByChannel.forEach { (channel, byNote) ->
      byNote.values.forEach { list ->
        list.forEach { active ->
          finalizeNote(channel, active, absoluteTime, 0)
        }
      }
    }
    sustainedNotes.forEach { (channel, notes) ->
      notes.forEach { (active, releaseVelocity) -> finalizeNote(channel, active, absoluteTime, releaseVelocity) }
    }

    return TrackParseResult(
      notesByChannel,
      trackName,
      instrumentNames,
      tempoBPM ?: fileTempoChanges?.lastOrNull()?.let {
        60_000_000.0f / it.microsecondsPerQuarter.toFloat()
      } ?: 120.0f,
      (fileTimeSignatureChanges ?: localTimeSignatureChanges)
        .firstOrNull { it.tick == 0L }
        ?.timeSignature ?: TimeSignature.COMMON_TIME,
      fileTempoChanges ?: tempoChanges,
      fileTimeSignatureChanges ?: localTimeSignatureChanges,
    )
  }

  private fun tickToMilliseconds(
    tick: Long,
    tempoChanges: List<TempoChange>,
  ): Long {
    var elapsedMicroseconds = 0.0
    var currentTick = 0L
    var currentTempo = 500_000

    for (tempoChange in tempoChanges) {
      if (tempoChange.tick > tick) break
      elapsedMicroseconds += (tempoChange.tick - currentTick) * currentTempo.toDouble()
      currentTick = tempoChange.tick
      currentTempo = tempoChange.microsecondsPerQuarter
    }

    elapsedMicroseconds += (tick - currentTick) * currentTempo.toDouble()
    return round(elapsedMicroseconds / (division * 1000.0)).toLong()
  }
}
