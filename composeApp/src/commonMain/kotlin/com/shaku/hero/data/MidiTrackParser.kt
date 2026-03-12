package com.shaku.hero.data

import kotlin.math.round

/**
 * Parses a single MIDI track.
 */
class MidiTrackParser(
    private val reader: MidiByteReader,
    private val division: Int
) {
    data class TrackParseResult(
        val notesByChannel: Map<Int, List<MidiNote>>,
        val trackName: String,
        val instrumentNames: Map<Int, String?>,
        val songName: String?,
        val tempoBPM: Float?
    )

    private data class ActiveNote(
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

    fun parse(offset: Int, length: Int): TrackParseResult {
        reader.setPosition(offset)
        val endPos = offset + length

        val notesByChannel = mutableMapOf<Int, MutableList<MidiNote>>()
        var trackName = ""
        val instrumentNames = mutableMapOf<Int, String?>()
        var songName: String? = null
        var tempoBPM: Float? = null

        var absoluteTime = 0L
        val activeNotes = mutableMapOf<Pair<Int, Int>, ActiveNote>()

        val currentPitchBend = mutableMapOf<Int, Float>()
        val currentVibrato = mutableMapOf<Int, Float>()
        val currentTremolo = mutableMapOf<Int, Float>()
        val currentDecay = mutableMapOf<Int, Float>()
        val currentExpression = mutableMapOf<Int, Float>()
        val currentBrightness = mutableMapOf<Int, Float>()
        val currentPortamento = mutableMapOf<Int, Boolean>()

        val tempoChanges = mutableListOf<Pair<Long, Int>>()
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

            when (type) {
                0x80, 0x90 -> {
                    val noteNumber = reader.readByte()
                    val velocity = reader.readByte()
                    val noteKey = Pair(channel, noteNumber)

                    if (type == 0x80 || velocity == 0) {
                        activeNotes.remove(noteKey)?.let { active ->
                            val durationTicks = absoluteTime - active.startTime
                            var tempoForNote = currentTempoMicrosecondsPerQuarter
                            for ((tick, tempo) in tempoChanges) {
                                if (active.startTime >= tick) tempoForNote = tempo
                                else break
                            }

                            val startTimeMs = (active.startTime * tempoForNote) / (division * 1000)
                            val durationMs = (durationTicks * tempoForNote) / (division * 1000)

                            val note = MidiNote(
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
                            notesByChannel.getOrPut(channel) { mutableListOf() }.add(note)
                        }
                    } else {
                        activeNotes[noteKey] = ActiveNote(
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
                }
                0xF0 -> {
                    if (eventType == 0xFF) {
                        val metaType = reader.readByte()
                        val metaLength = reader.readVariableLengthQuantity()
                        val metaStart = reader.pos

                        when (metaType) {
                            0x03 -> {
                                val name = reader.readString(metaLength)
                                if (trackName.isEmpty()) trackName = name
                                if (songName == null) songName = name
                            }
                            0x04 -> {
                                val name = reader.readString(metaLength)
                                if (trackName.isEmpty()) trackName = name
                            }
                            0x01 -> {
                                val text = reader.readString(metaLength)
                                if (trackName.isEmpty()) trackName = text
                                if (songName == null) songName = text
                            }
                            0x51 -> {
                                if (metaLength >= 3) {
                                    val b1 = reader.readByte()
                                    val b2 = reader.readByte()
                                    val b3 = reader.readByte()
                                    val microsecondsPerBeat = (b1 shl 16) or (b2 shl 8) or b3
                                    currentTempoMicrosecondsPerQuarter = microsecondsPerBeat
                                    tempoChanges.add(Pair(absoluteTime, microsecondsPerBeat))
                                    tempoBPM = 60_000_000.0f / microsecondsPerBeat.toFloat()
                                    reader.skip(metaLength - 3)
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
                            activeNotes.filter { it.key.first == channel }.forEach { it.value.vibrato = floatVal }
                        }
                        0x07, 0x0B -> { // Volume or Expression
                            currentExpression[channel] = floatVal
                            activeNotes.filter { it.key.first == channel }.forEach { it.value.expression = floatVal }
                        }
                        0x41 -> { // Portamento On/Off
                            val on = value >= 0x40
                            currentPortamento[channel] = on
                            activeNotes.filter { it.key.first == channel }.forEach { it.value.portamento = on }
                        }
                        0x4A -> { // Brightness
                            currentBrightness[channel] = floatVal
                            activeNotes.filter { it.key.first == channel }.forEach { it.value.brightness = floatVal }
                        }
                        0x4B -> { // Decay Time
                            currentDecay[channel] = floatVal
                            activeNotes.filter { it.key.first == channel }.forEach { it.value.decay = floatVal }
                        }
                        0x5C -> { // Tremolo Level
                            currentTremolo[channel] = floatVal
                            activeNotes.filter { it.key.first == channel }.forEach { it.value.tremolo = floatVal }
                        }
                    }
                }
                0xE0 -> {
                    val lsb = reader.readByte()
                    val msb = reader.readByte()
                    val bendValue = (msb shl 7) or lsb
                    val semitones = ((bendValue - 8192) / 8192f) * 2f
                    currentPitchBend[channel] = semitones
                    activeNotes.filter { it.key.first == channel }.forEach { it.value.pitchBend = semitones }
                }
                0xA0 -> {
                    val noteNumber = reader.readByte()
                    val pressure = reader.readByte()
                    activeNotes[Pair(channel, noteNumber)]?.aftertouch = pressure.toFloat() / 127f
                }
                0xD0 -> {
                    val pressure = reader.readByte()
                    val floatPress = pressure.toFloat() / 127f
                    activeNotes.filter { it.key.first == channel }.forEach { it.value.aftertouch = floatPress }
                }
            }
        }

        return TrackParseResult(
            notesByChannel,
            trackName,
            instrumentNames,
            songName,
            tempoBPM ?: 120.0f
        )
    }
}
