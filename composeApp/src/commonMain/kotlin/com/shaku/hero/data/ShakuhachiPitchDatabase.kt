package com.shaku.hero.data

import kotlin.math.abs

/**
 * Data class representing a Shakuhachi note with its frequency and fingerings
 */
data class ShakuhachiPitch(
  val note: ShakuhachiNote,
  val frequency: Float,
  val westernNote: String,
  val holeStates: List<HoleState>,
)

data class ShakuhachiPitchWithRegister(
  val note: ShakuhachiNote,
  val register: ShakuhachiRegister,
  val frequency: Float,
)

data class PitchDetectionResultWithRegister(
  val pitch: ShakuhachiPitchWithRegister,
  val proximity: Float,
)

/**
 * Shakuhachi pitch database based on the pitch guide
 */
object ShakuhachiPitchDatabase {
  /**
   * Get all pitches for a given Shakuhachi length and register
   */
  fun getPitches(
    length: ShakuhachiLength,
    register: ShakuhachiRegister?,
    customRange: CustomPitchRange? = null,
    includeKskSpecificNotes: Boolean = false,
    instrumentCalibration: InstrumentPitchCalibration = InstrumentPitchCalibration.EMPTY,
  ): List<ShakuhachiPitch> {
    if (register == null ||
      (instrumentCalibration.entries.isEmpty() && (customRange == null || register == ShakuhachiRegister.DAI_KAN))
    ) {
      return computePitches(length.value.toDouble(), register, includeKskSpecificNotes)
    }
    val registers = listOf(register)
    return registers.flatMap { pitchRegister ->
      computePitches(length.value.toDouble(), pitchRegister, includeKskSpecificNotes).map { pitch ->
        val fallbackFrequency =
          if (customRange != null && pitchRegister != ShakuhachiRegister.DAI_KAN) {
            customRange.frequency(pitch.note, pitchRegister)
          } else {
            pitch.frequency
          }
        val frequency =
          instrumentCalibration.targetFrequencyFor(pitch.note, length, pitchRegister, fallbackFrequency) ?: fallbackFrequency
        pitch.copy(frequency = frequency)
      }
    }
  }

  fun getPitchesWithRegister(length: ShakuhachiLength): List<ShakuhachiPitchWithRegister> {
    val roMidi =
      ShakuhachiLengthToMidiConverter.lengthToRoMidiNote(shakuToCm(length.value))

    return ShakuhachiRegister.allRegisters.flatMap { register ->
      ShakuhachiNote.entries
        .filter { it != ShakuhachiNote.REST && it != ShakuhachiNote.PHRASE_END && it != ShakuhachiNote.KSK_U }
        .map { note ->
          val freq = pitchFrequency(roMidi, note, register)
          ShakuhachiPitchWithRegister(note, register, freq)
        }
    }
  }

  fun findClosestPitchWithRegister(
    frequency: Float,
    length: ShakuhachiLength,
  ): PitchDetectionResultWithRegister? {
    val pitches = getPitchesWithRegister(length)
    if (pitches.isEmpty()) return null

    var minDifference = Float.MAX_VALUE
    var closest: ShakuhachiPitchWithRegister? = null
    val epsilon = 1e-6f

    fun shouldPreferPitch(
      current: ShakuhachiPitchWithRegister,
      candidate: ShakuhachiPitchWithRegister,
    ): Boolean =
      candidate.note.intervalFromRo < current.note.intervalFromRo &&
        candidate.register.registerShift > current.register.registerShift

    for (pitch in pitches) {
      val difference = abs(frequency - pitch.frequency)
      if (difference < minDifference) {
        minDifference = difference
        closest = pitch
      } else if (abs(difference - minDifference) <= epsilon &&
        closest != null &&
        shouldPreferPitch(closest, pitch)
      ) {
        closest = pitch
      }
    }

    val chosen = closest ?: return null
    val proximity =
      1.0f - (minDifference / (frequency * 0.1f)).coerceAtMost(1.0f)

    return PitchDetectionResultWithRegister(chosen, proximity.coerceIn(0.0f, 1.0f))
  }

  fun computePitches(
    lengthShaku: Double,
    register: ShakuhachiRegister?,
    includeKskSpecificNotes: Boolean = false,
  ): List<ShakuhachiPitch> {
    val roMidi =
      ShakuhachiLengthToMidiConverter.lengthToRoMidiNote(shakuToCm(lengthShaku.toFloat()))

    if (register == null) {
      // When no register is specified, get all pitches from all registers
      val pitchMap = mutableMapOf<Int, ShakuhachiPitch>()

      for (reg in ShakuhachiRegister.allRegisters) {
        val pitchesForRegister =
          ShakuhachiNote.entries
            .filter {
              it != ShakuhachiNote.REST &&
                it != ShakuhachiNote.PHRASE_END &&
                (it != ShakuhachiNote.KSK_U || includeKskSpecificNotes && reg == ShakuhachiRegister.OTSU)
            }.map { note ->
              val interval = note.intervalFromRo + reg.registerShift
              val midi = roMidi + interval
              val freq = pitchFrequency(roMidi, note, reg)

              val westernNote = NoteFrequencyConverter.frequencyToNote(freq)
              midi to ShakuhachiPitch(note, freq, westernNote, note.holeStates)
            }

        for ((midi, pitch) in pitchesForRegister) {
          // If MIDI already exists, prefer RO over HI
          if (pitchMap.containsKey(midi)) {
            val existing = pitchMap[midi]!!
            if (pitch.note == ShakuhachiNote.RO && existing.note != ShakuhachiNote.RO) {
              pitchMap[midi] = pitch
            }
          } else {
            pitchMap[midi] = pitch
          }
        }
      }

      return pitchMap.values.toList()
    } else {
      // Original behavior when register is specified
      return ShakuhachiNote.entries
        .filter {
          it != ShakuhachiNote.REST &&
            it != ShakuhachiNote.PHRASE_END &&
            (it != ShakuhachiNote.KSK_U || includeKskSpecificNotes && register == ShakuhachiRegister.OTSU)
        }.map { note ->
          val interval = note.intervalFromRo + register.registerShift
          val midi = roMidi + interval
          val freq = pitchFrequency(roMidi, note, register)

          val westernNote = NoteFrequencyConverter.frequencyToNote(freq)
          ShakuhachiPitch(note, freq, westernNote, note.holeStates)
        }
    }
  }

  fun matchesPitch(
    frequency: Float,
    note: ShakuhachiNote,
    length: ShakuhachiLength,
    register: ShakuhachiRegister,
    customRange: CustomPitchRange? = null,
    includeKskSpecificNotes: Boolean = false,
  ): Boolean =
    findClosestPitch(
      frequency,
      length,
      register,
      customRange,
      includeKskSpecificNotes,
      InstrumentPitchCalibration.EMPTY,
    )?.pitch?.note == note

  /**
   * Get the closest Shakuhachi pitch for a detected frequency
   */
  fun findClosestPitch(
    frequency: Float,
    length: ShakuhachiLength,
    register: ShakuhachiRegister?,
    customRange: CustomPitchRange? = null,
    includeKskSpecificNotes: Boolean = false,
    instrumentCalibration: InstrumentPitchCalibration = InstrumentPitchCalibration.EMPTY,
  ): PitchDetectionResult? {
    val pitches = getPitches(length, register, customRange, includeKskSpecificNotes, instrumentCalibration)

    if (pitches.isEmpty()) return null

    // Define main notes (non-meri variants)
    val mainNotes =
      setOf(
        ShakuhachiNote.RO,
        ShakuhachiNote.TSU,
        ShakuhachiNote.RE,
        ShakuhachiNote.CHI,
        ShakuhachiNote.RI,
        ShakuhachiNote.HI,
      )

    // Find all pitches with the minimum difference
    var minDifference = Float.MAX_VALUE
    val closestPitches = mutableListOf<ShakuhachiPitch>()

    for (pitch in pitches) {
      val difference = abs(frequency - pitch.frequency)
      if (difference < minDifference) {
        minDifference = difference
        closestPitches.clear()
        closestPitches.add(pitch)
      } else if (difference == minDifference) {
        closestPitches.add(pitch)
      }
    }

    // Prefer main notes if available
    val preferredPitch =
      closestPitches.firstOrNull { it.note in mainNotes } ?: closestPitches.first()

    // Calculate how close we are (0 = exact, 1 = far away)
    val proximity =
      1.0f - (minDifference / (frequency * 0.1f)).coerceAtMost(1.0f)

    return PitchDetectionResult(preferredPitch, proximity.coerceIn(0.0f, 1.0f))
  }

  /**
   * Get surrounding notes for a detected frequency
   * Returns upper note (lowest ≥ detected), current note, and lower note (highest ≤ detected)
   */
  fun findSurroundingPitches(
    frequency: Float,
    length: ShakuhachiLength,
    register: ShakuhachiRegister,
    customRange: CustomPitchRange? = null,
    includeKskSpecificNotes: Boolean = false,
    instrumentCalibration: InstrumentPitchCalibration = InstrumentPitchCalibration.EMPTY,
  ): SurroundingPitches? {
    val pitches = getPitches(length, register, customRange, includeKskSpecificNotes, instrumentCalibration)
    if (pitches.isEmpty()) return null

    // Sort pitches by frequency to find surrounding notes
    val sortedPitches = pitches.sortedBy { it.frequency }

    return findClosestPair(frequency, sortedPitches)
  }

  /**
   * Find the closest pair of notes surrounding a target frequency
   */
  private fun findClosestPair(
    targetFrequency: Float,
    sortedPitches: List<ShakuhachiPitch>,
  ): SurroundingPitches {
    var upperNote: ShakuhachiPitch? = null // Highest note ≤ target
    var lowerNote: ShakuhachiPitch? = null // Lowest note ≥ target
    var closestNote: ShakuhachiPitch? = null

    for (pitch in sortedPitches) {
      val distanceToPitch = abs(pitch.frequency - targetFrequency)
      val distanceToClosest =
        if (closestNote == null) {
          Float.MAX_VALUE
        } else {
          abs(closestNote.frequency - targetFrequency)
        }

      if (distanceToPitch < distanceToClosest) {
        closestNote = pitch
      }

      if (pitch.frequency <= targetFrequency) {
        if (lowerNote == null) {
          lowerNote = pitch
        } else if (pitch.frequency > lowerNote.frequency) {
          lowerNote = pitch
        }
      }

      if (pitch.frequency >= targetFrequency) {
        if (upperNote == null) {
          upperNote = pitch
        } else if (pitch.frequency < upperNote.frequency) {
          upperNote = pitch
        }
      }
    }

    if (closestNote == null) {
      return SurroundingPitches(upperNote, null, lowerNote)
    }

    return SurroundingPitches(
      upperNote,
      ShakuhachiPitch(
        closestNote.note,
        targetFrequency,
        closestNote.westernNote,
        closestNote.holeStates,
      ),
      lowerNote,
    )
  }

  private fun pitchFrequency(
    roMidi: Int,
    note: ShakuhachiNote,
    register: ShakuhachiRegister,
  ): Float =
    NoteFrequencyConverter.midiPositionToFrequency(
      (roMidi + note.intervalFromRo + register.registerShift).toDouble(),
    )

  /**
   * Get all available Shakuhachi lengths
   */
  fun getAllLengths(): List<ShakuhachiLength> = ShakuhachiLength.allLengths

  /**
   * Get all available registers
   */
  fun getAllRegisters(): List<ShakuhachiRegister> = ShakuhachiRegister.allRegisters
}
