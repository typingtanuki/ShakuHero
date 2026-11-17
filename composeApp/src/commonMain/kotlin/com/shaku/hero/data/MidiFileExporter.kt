package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.roundToLong

/** Encodes a song as a single-track Standard MIDI File (format 0, 480 PPQ). */
object MidiFileExporter {
  private const val TICKS_PER_QUARTER = 480L
  private const val TICKS_PER_SIXTEENTH = TICKS_PER_QUARTER / 4
  private const val MAX_VARIABLE_LENGTH = 0x0FFFFFFFL
  private const val PITCH_BEND_RANGE_SEMITONES = 2f

  fun encode(
    song: ShakuhachiSong,
    fallbackTempoBpm: Float,
  ): ByteArray {
    require(fallbackTempoBpm.isFinite() && fallbackTempoBpm > 0f) { "Tempo must be positive and finite." }
    val tempo = song.initialTempoBpm ?: fallbackTempoBpm
    val events = mutableListOf<MidiEvent>()
    var sequence = 0

    fun addEvent(
      tick: Long,
      priority: Int,
      bytes: IntArray,
    ) {
      require(tick >= 0L) { "MIDI event time cannot be negative." }
      events.add(MidiEvent(tick, priority, sequence++, bytes))
    }

    fun addMetaEvent(
      tick: Long,
      priority: Int,
      type: Int,
      data: ByteArray,
    ) {
      val writer = MidiByteWriter()
      writer.writeByte(0xFF)
      writer.writeByte(type)
      writer.writeVariableLength(data.size.toLong())
      writer.writeBytes(data)
      val encoded = writer.toByteArray()
      addEvent(tick, priority, IntArray(encoded.size) { index -> encoded[index].toInt() and 0xFF })
    }

    addMetaEvent(0L, -3, 0x03, song.title.encodeToByteArray())
    addMetaEvent(0L, -2, 0x51, tempoBytes(tempo))
    addMetaEvent(0L, -1, 0x58, timeSignatureBytes(song.timeSignature))
    song.tempoChanges.forEach { change ->
      require(change.positionInSixteenths.isFinite() && change.positionInSixteenths >= 0.0) {
        "Tempo change position must be finite and nonnegative."
      }
      addMetaEvent(sixteenthsToTicks(change.positionInSixteenths), -2, 0x51, tempoBytes(change.beatsPerMinute))
    }
    song.timeSignatureChanges.forEach { change ->
      require(change.positionInSixteenths.isFinite() && change.positionInSixteenths >= 0.0) {
        "Time signature change position must be finite and nonnegative."
      }
      addMetaEvent(
        sixteenthsToTicks(change.positionInSixteenths),
        -1,
        0x58,
        timeSignatureBytes(change.timeSignature),
      )
    }

    addEvent(0L, 0, intArrayOf(0xB0, 101, 0))
    addEvent(0L, 0, intArrayOf(0xB0, 100, 0))
    addEvent(0L, 0, intArrayOf(0xB0, 6, PITCH_BEND_RANGE_SEMITONES.toInt()))
    addEvent(0L, 0, intArrayOf(0xB0, 38, 0))
    addEvent(0L, 0, intArrayOf(0xB0, 101, 127))
    addEvent(0L, 0, intArrayOf(0xB0, 100, 127))

    val measuredTiming = song.tempoChanges.isEmpty() && song.notes.any { it.measuredDurationMs != null }
    var measuredCursorMs = 0L
    var sequentialSixteenthCursor = 0.0
    val defaultLength = song.recommendedLength ?: ShakuhachiLength.L_1_8
    val roMidiNote = ShakuhachiLengthToMidiConverter.lengthToRoMidiNote(shakuToCm(defaultLength.value))

    song.notes.forEachIndexed { index, note ->
      val timing = song.kinkoScoreTiming?.noteTimings?.get(index)
      val scoreStart = timing?.onsetInSixteenths?.toDouble() ?: sequentialSixteenthCursor
      val scoreDuration = timing?.durationInSixteenths?.toDouble() ?: note.noteDuration.toDouble()
      val startTick: Long
      val durationTicks: Long
      if (measuredTiming) {
        val durationMs =
          note.measuredDurationMs
            ?: (note.noteDuration * 60_000.0 / (tempo * 4.0)).roundToLong()
        val nonnegativeDurationMs = durationMs.coerceAtLeast(0L)
        startTick = millisecondsToTicks(measuredCursorMs, tempo)
        durationTicks = millisecondsToTicks(nonnegativeDurationMs, tempo)
        require(measuredCursorMs <= Long.MAX_VALUE - nonnegativeDurationMs) { "MIDI song duration overflowed." }
        measuredCursorMs += nonnegativeDurationMs
      } else {
        startTick = sixteenthsToTicks(scoreStart)
        durationTicks = sixteenthsToTicks(scoreDuration)
      }
      sequentialSixteenthCursor = scoreStart + scoreDuration

      if (note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END && durationTicks > 0L) {
        addNoteEvents(
          note = note,
          startTick = startTick,
          durationTicks = durationTicks,
          sourceDurationSixteenths = scoreDuration,
          roMidiNote = roMidiNote,
          addEvent = ::addEvent,
        )
      }
    }

    val track = MidiByteWriter()
    events.sortWith(compareBy<MidiEvent>({ it.tick }, { it.priority }, { it.sequence }))
    var previousTick = 0L
    events.forEach { event ->
      track.writeVariableLength(event.tick - previousTick)
      event.bytes.forEach(track::writeByte)
      previousTick = event.tick
    }
    track.writeVariableLength(0L)
    track.writeByte(0xFF)
    track.writeByte(0x2F)
    track.writeByte(0)

    val file = MidiByteWriter()
    file.writeAscii("MThd")
    file.writeInt(6)
    file.writeShort(0)
    file.writeShort(1)
    file.writeShort(TICKS_PER_QUARTER.toInt())
    file.writeAscii("MTrk")
    file.writeInt(track.size)
    file.writeBytes(track.toByteArray())
    return file.toByteArray()
  }

  private fun addNoteEvents(
    note: ShakuhachiNoteWithRegister,
    startTick: Long,
    durationTicks: Long,
    sourceDurationSixteenths: Double,
    roMidiNote: Int,
    addEvent: (Long, Int, IntArray) -> Unit,
  ) {
    val midiNote = roMidiNote + note.note.intervalFromRo + note.register.registerShift
    require(midiNote in 0..127) { "Note ${note.note} is outside the MIDI note range." }
    val endTick = startTick + durationTicks
    require(endTick >= startTick) { "MIDI note end time overflowed." }

    val hasPitchBend = note.pitchBend != 0f || note.expressionCurve.any { it.pitchBend != null }
    val initialBend = note.expressionCurve.firstOrNull { it.positionInSixteenths == 0.0 }?.pitchBend ?: note.pitchBend
    if (hasPitchBend) addPitchBend(addEvent, startTick, initialBend, 2)
    addEvent(startTick, 2, intArrayOf(0xB0, 7, controlValue(note.volume)))
    addEvent(startTick, 2, intArrayOf(0xB0, 11, controlValue(note.expression)))
    addEvent(startTick, 2, intArrayOf(0xB0, 74, controlValue(note.brightness)))
    addEvent(startTick, 2, intArrayOf(0xB0, 65, if (note.portamento) 127 else 0))
    addEvent(startTick, 2, intArrayOf(0xB0, 1, controlValue(note.vibrato)))
    addEvent(startTick, 2, intArrayOf(0xB0, 92, controlValue(note.tremoloAmplitude)))
    addEvent(startTick, 2, intArrayOf(0xD0, controlValue(note.aftertouch)))
    addEvent(startTick, 3, intArrayOf(0x90, midiNote, controlValue(note.attackStrength).coerceIn(1, 127)))
    addEvent(endTick, 0, intArrayOf(0x80, midiNote, controlValue(note.releaseStrength)))

    note.expressionCurve.forEach { point ->
      require(point.positionInSixteenths.isFinite()) { "Expression point position must be finite." }
      val relativeSixteenths = point.positionInSixteenths.coerceIn(0.0, sourceDurationSixteenths)
      val relativeTick =
        if (sourceDurationSixteenths > 0.0) {
          (relativeSixteenths / sourceDurationSixteenths * durationTicks).roundToLong()
        } else {
          0L
        }
      val eventTick = startTick + relativeTick
      point.pitchBend?.let { addPitchBend(addEvent, eventTick, it, 2) }
      point.expression?.let { addEvent(eventTick, 2, intArrayOf(0xB0, 11, controlValue(it))) }
      point.brightness?.let { addEvent(eventTick, 2, intArrayOf(0xB0, 74, controlValue(it))) }
      point.aftertouch?.let { addEvent(eventTick, 2, intArrayOf(0xD0, controlValue(it))) }
      point.portamento?.let { addEvent(eventTick, 2, intArrayOf(0xB0, 65, if (it) 127 else 0)) }
      point.vibrato?.let { addEvent(eventTick, 2, intArrayOf(0xB0, 1, controlValue(it))) }
      point.tremoloAmplitude?.let { addEvent(eventTick, 2, intArrayOf(0xB0, 92, controlValue(it))) }
    }
    if (hasPitchBend) addPitchBend(addEvent, endTick, 0f, 1)
  }

  private fun addPitchBend(
    addEvent: (Long, Int, IntArray) -> Unit,
    tick: Long,
    semitones: Float,
    priority: Int,
  ) {
    require(semitones.isFinite()) { "Pitch bend must be finite." }
    val scaled =
      (8192.0 + semitones.coerceIn(-PITCH_BEND_RANGE_SEMITONES, PITCH_BEND_RANGE_SEMITONES) * 8192.0 / PITCH_BEND_RANGE_SEMITONES)
        .roundToLong()
        .toInt()
        .coerceIn(0, 16383)
    addEvent(tick, priority, intArrayOf(0xE0, scaled and 0x7F, scaled shr 7))
  }

  private fun tempoBytes(beatsPerMinute: Float): ByteArray {
    require(beatsPerMinute.isFinite() && beatsPerMinute > 0f) { "Tempo must be positive and finite." }
    val microsPerQuarter = (60_000_000.0 / beatsPerMinute).roundToLong()
    require(microsPerQuarter in 1..0xFFFFFF) { "Tempo cannot be represented in a MIDI file." }
    return byteArrayOf(
      (microsPerQuarter shr 16).toByte(),
      (microsPerQuarter shr 8).toByte(),
      microsPerQuarter.toByte(),
    )
  }

  private fun timeSignatureBytes(timeSignature: TimeSignature): ByteArray {
    require(
      timeSignature.denominator > 0 &&
        (timeSignature.denominator and (timeSignature.denominator - 1)) == 0,
    ) {
      "MIDI time signature denominator must be a power of two."
    }
    var denominatorPower = 0
    var denominator = timeSignature.denominator
    while (denominator > 1) {
      denominator = denominator ushr 1
      denominatorPower++
    }
    return byteArrayOf(timeSignature.numerator.toByte(), denominatorPower.toByte(), 24, 8)
  }

  private fun millisecondsToTicks(
    milliseconds: Long,
    beatsPerMinute: Float,
  ): Long = (milliseconds.toDouble() * beatsPerMinute * TICKS_PER_QUARTER / 60_000.0).roundToLong()

  private fun sixteenthsToTicks(sixteenths: Double): Long {
    require(sixteenths.isFinite() && sixteenths >= 0.0) { "MIDI position must be finite and nonnegative." }
    return (sixteenths * TICKS_PER_SIXTEENTH).roundToLong()
  }

  private fun controlValue(value: Float): Int {
    require(value.isFinite()) { "MIDI expression value must be finite." }
    return (value.coerceIn(0f, 1f) * 127f).roundToLong().toInt()
  }

  private data class MidiEvent(
    val tick: Long,
    val priority: Int,
    val sequence: Int,
    val bytes: IntArray,
  )

  private class MidiByteWriter {
    private var bytes = ByteArray(256)
    private var count = 0
    val size: Int get() = count

    fun writeByte(value: Int) {
      ensureCapacity(1)
      bytes[count++] = value.toByte()
    }

    fun writeShort(value: Int) {
      writeByte(value ushr 8)
      writeByte(value)
    }

    fun writeInt(value: Int) {
      writeByte(value ushr 24)
      writeByte(value ushr 16)
      writeByte(value ushr 8)
      writeByte(value)
    }

    fun writeAscii(value: String) {
      value.encodeToByteArray().forEach { writeByte(it.toInt()) }
    }

    fun writeBytes(value: ByteArray) {
      ensureCapacity(value.size)
      value.copyInto(bytes, count)
      count += value.size
    }

    fun writeVariableLength(value: Long) {
      require(value in 0..MAX_VARIABLE_LENGTH) { "MIDI event delta exceeds the supported variable-length range." }
      var encoded = value.toInt() and 0x7F
      var remaining = value ushr 7
      while (remaining > 0L) {
        encoded = (encoded shl 8) or ((remaining.toInt() and 0x7F) or 0x80)
        remaining = remaining ushr 7
      }
      while (true) {
        writeByte(encoded and 0xFF)
        if (encoded and 0x80 == 0) break
        encoded = encoded ushr 8
      }
    }

    fun toByteArray(): ByteArray = bytes.copyOf(count)

    private fun ensureCapacity(additionalBytes: Int) {
      val required = count + additionalBytes
      if (required > bytes.size) bytes = bytes.copyOf(maxOf(required, bytes.size * 2))
    }
  }
}
