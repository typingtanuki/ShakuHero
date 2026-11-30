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
    var breathController: Float = 1.0f,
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
    val currentProgramByChannel = mutableMapOf<Int, Int>()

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
    val currentBreathController = mutableMapOf<Int, Float>()
    val currentBrightness = mutableMapOf<Int, Float>()
    val currentPitchBendValue = mutableMapOf<Int, Int>()
    val pitchBendRange = mutableMapOf<Int, Float>()
    val fineTuning = mutableMapOf<Int, Float>()
    val selectedRpnMsb = mutableMapOf<Int, Int>()
    val selectedRpnLsb = mutableMapOf<Int, Int>()
    val rpnDataMsb = mutableMapOf<Pair<Int, Int>, Int>()
    val rpnDataLsb = mutableMapOf<Pair<Int, Int>, Int>()
    val currentPortamento = mutableMapOf<Int, Boolean>()

    val tempoChanges = mutableListOf<TempoChange>()
    val localTimeSignatureChanges = mutableListOf<MidiMeterChange>()
    val unsupportedFeatures = mutableSetOf<String>()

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

    fun currentPitchBendSemitones(channel: Int): Float =
      (((currentPitchBendValue[channel] ?: 8192) - 8192) / 8192f) * (pitchBendRange[channel] ?: 2f) +
        (fineTuning[channel] ?: 0f)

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
      val roundedDurationMs = round(durationMs.toDouble())
      require(roundedDurationMs >= 0.0 && roundedDurationMs <= Int.MAX_VALUE.toDouble()) {
        "MIDI note duration is outside the supported 0..${Int.MAX_VALUE} ms range: $roundedDurationMs"
      }

      val note =
        MidiNote(
          midiNumber = active.noteNumber,
          startTimeMs = startTimeMs,
          durationMs = roundedDurationMs.toInt(),
          velocity = active.velocity.toFloat() / 127.0f,
          releaseVelocity = releaseVelocity.toFloat() / 127.0f,
          pitchBend = active.pitchBend,
          vibrato = active.vibrato,
          tremoloAmplitude = active.tremoloAmplitude,
          decay = active.decay,
          expression =
            active.expressionCurve.firstOrNull()?.expression
              ?: (active.expression * active.channelVolume * active.breathController),
          brightness = active.brightness,
          aftertouch = active.aftertouch,
          portamento = active.portamento,
          startTimeInSixteenths = active.startTime * 4.0 / division,
          durationInSixteenths = durationTicks * 4.0 / division,
          startTick = active.startTime,
          endTick = endTime,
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
        sustainedNotes[channel]?.forEach { sustainedNote ->
          block(sustainedNote.first)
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
            instrumentNames[channel] =
              if (channel == GENERAL_MIDI_PERCUSSION_CHANNEL) {
                "Percussion"
              } else {
                MidiInstruments.getOrNull(currentProgramByChannel[channel] ?: 0)
              }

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
                breathController = currentBreathController[channel] ?: 1.0f,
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
                expression = newActive.expression * newActive.channelVolume * newActive.breathController,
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
            val message = reader.copyOfRange(reader.pos, reader.pos + lengthValue)
            reader.skip(lengthValue)
            val gmSystemOn = message.contentEquals(byteArrayOf(0x7E, 0x7F, 0x09, 0x01, 0xF7.toByte()))
            val masterVolumeInitialization =
              eventType == 0xF0 &&
                absoluteTime == 0L &&
                message.size == 7 &&
                message[0] == 0x7F.toByte() &&
                message[2] == 0x04.toByte() &&
                message[3] == 0x01.toByte() &&
                message[6] == 0xF7.toByte() &&
                (((message[5].toInt() and 0x7F) shl 7) or (message[4].toInt() and 0x7F)) >= 16256
            if (!gmSystemOn && !masterVolumeInitialization) unsupportedFeatures.add("SysEx")
          } else {
            unsupportedFeatures.add("System event 0x${eventType.toString(16)}")
            reader.skip(
              when (eventType) {
                0xF1, 0xF3 -> 1
                0xF2 -> 2
                else -> 0
              },
            )
          }
        }

        0xC0 -> {
          currentProgramByChannel[channel] = reader.readByte()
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

            0x02 -> {
              currentBreathController[channel] = floatVal
              forEachActive(channel) {
                it.breathController = floatVal
                recordExpression(it, expression = it.expression * it.channelVolume * floatVal)
              }
            }

            0x06, 0x26 -> {
              val rpnMsb = selectedRpnMsb[channel] ?: 127
              val rpnLsb = selectedRpnLsb[channel] ?: 127
              if (rpnMsb == 0 && rpnLsb in 0..1) {
                val rpn = channel to rpnLsb
                if (controller == 0x06) {
                  rpnDataMsb[rpn] = value
                } else {
                  rpnDataLsb[rpn] = value
                }
                if (rpnLsb == 0) {
                  pitchBendRange[channel] =
                    (rpnDataMsb[rpn] ?: 2).toFloat() + (rpnDataLsb[rpn] ?: 0).toFloat() / 100f
                } else {
                  val data = ((rpnDataMsb[rpn] ?: 64) shl 7) or (rpnDataLsb[rpn] ?: 0)
                  fineTuning[channel] = (data - 8192) / 8192f
                }
                val semitones = currentPitchBendSemitones(channel)
                currentPitchBend[channel] = semitones
                forEachActive(channel) {
                  it.pitchBend = semitones
                  recordExpression(it, pitchBend = semitones)
                }
              } else {
                unsupportedFeatures.add("Data Entry for RPN $rpnMsb/$rpnLsb")
              }
            }

            0x64 -> selectedRpnLsb[channel] = value
            0x65 -> selectedRpnMsb[channel] = value

            0x07 -> {
              currentChannelVolume[channel] = floatVal
              forEachActive(channel) {
                it.channelVolume = floatVal
                recordExpression(it, expression = it.expression * floatVal * it.breathController)
              }
            }

            0x0B -> {
              currentExpression[channel] = floatVal
              forEachActive(channel) {
                it.expression = floatVal
                recordExpression(it, expression = it.channelVolume * floatVal * it.breathController)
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

            0x79 -> {
              currentPitchBendValue[channel] = 8192
              currentVibrato[channel] = 0f
              currentChannelVolume[channel] = 1f
              currentExpression[channel] = 1f
              currentBreathController[channel] = 1f
              currentBrightness[channel] = 0.5f
              currentDecay[channel] = 0f
              currentTremoloAmplitude[channel] = 0f
              currentPortamento[channel] = false
              val semitones = currentPitchBendSemitones(channel)
              currentPitchBend[channel] = semitones
              forEachActive(channel) {
                it.pitchBend = semitones
                it.vibrato = 0f
                it.channelVolume = 1f
                it.expression = 1f
                it.breathController = 1f
                it.brightness = 0.5f
                it.decay = 0f
                it.tremoloAmplitude = 0f
                it.aftertouch = 0f
                it.portamento = false
                recordExpression(
                  it,
                  pitchBend = semitones,
                  vibrato = 0f,
                  tremoloAmplitude = 0f,
                  decay = 0f,
                  expression = 1f,
                  brightness = 0.5f,
                  aftertouch = 0f,
                  portamento = false,
                )
              }
              if (sustainDown[channel] == true) {
                sustainDown[channel] = false
                sustainedNotes.remove(channel)?.forEach { (active, releaseVelocity) ->
                  finalizeNote(channel, active, absoluteTime, releaseVelocity)
                }
              }
            }

            // These bank, mix, and timbre controls do not map to note events in shakuhachi conversion.
            0x00, 0x0A, 0x0C, 0x20, 0x47, 0x48, 0x49, 0x54, 0x5B, 0x5D -> Unit
            else -> unsupportedFeatures.add("Control Change $controller")
          }
        }

        0xE0 -> {
          val lsb = reader.readByte()
          val msb = reader.readByte()
          currentPitchBendValue[channel] = (msb shl 7) or lsb
          val semitones = currentPitchBendSemitones(channel)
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
      unsupportedFeatures.toList(),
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
