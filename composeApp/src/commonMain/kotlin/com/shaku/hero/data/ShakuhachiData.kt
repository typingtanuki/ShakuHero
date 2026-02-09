package com.shaku.hero.data

import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToInt

/**
 * Shakuhachi length options
 */
enum class ShakuhachiLength(val value: Float, val displayName: String) {
    L_1_3(1.3f, "1.3 Shaku"),
    L_1_4(1.4f, "1.4 Shaku"),
    L_1_5(1.5f, "1.5 Shaku"),
    L_1_6(1.6f, "1.6 Shaku"),
    L_1_7(1.7f, "1.7 Shaku"),
    L_1_8(1.8f, "1.8 Shaku"),
    L_1_9(1.9f, "1.9 Shaku"),
    L_2_0(2.0f, "2.0 Shaku"),
    L_2_1(2.1f, "2.1 Shaku"),
    L_2_3(2.3f, "2.3 Shaku"),
    L_2_4(2.4f, "2.4 Shaku"),
    L_2_6(2.6f, "2.6 Shaku"),
    L_2_8(2.8f, "2.8 Shaku");

    companion object {
        fun fromValue(value: Float): ShakuhachiLength? {
            return values().find { it.value == value }
        }

        val allLengths: List<ShakuhachiLength> = values().toList()
    }
}

/**
 * Shakuhachi register options
 */
enum class ShakuhachiRegister(val displayName: String) {
    OTSU("Otsu"),
    KAN("Kan"),
    DAI_KAN("Dai Kan");

    companion object {
        val allRegisters: List<ShakuhachiRegister> = values().toList()
    }
}

/**
 * Shakuhachi note names
 */
enum class ShakuhachiNote(val displayName: String, val shortName: String) {
    RO("Ro", "Ro"),
    RO_M("Ro (Meri)", "Ro M"),
    TSU("Tsu", "Tsu"),
    TSU_M("Tsu (Meri)", "Tsu M"),
    TSU_DM("Tsu (Dai Meri)", "Tsu DM"),
    RE("Re", "Re"),
    RE_M("Re (Meri)", "Re M"),
    CHI("Chi", "Chi"),
    CHI_M("Chi (Meri)", "Chi M"),
    RI("Ri", "Ri"),
    RI_M("Ri (Meri)", "Ri M"),
    RI_DM("Ri (Dai Meri)", "Ri DM"),
    RO_PRIME("Ro'", "Ro'"),
    RO_PRIME_M("Ro' (Meri)", "Ro' M");

    companion object {
        val allNotes: List<ShakuhachiNote> = values().toList()
    }
}

/**
 * Hole state enum for shakuhachi fingerings
 */
enum class HoleState {
    OPEN,           // Hole is open
    CLOSED,         // Hole is fully closed
    PARTIALLY_CLOSED // Hole is partially closed (meri, dai meri)
}

/**
 * Data class representing a Shakuhachi note with its frequency and fingerings
 */
data class ShakuhachiPitch(
    val note: ShakuhachiNote,
    val frequency: Float, // in Hz
    val westernNote: String, // Western note equivalent (e.g., "C", "D#", etc.)
    val holeStates: List<HoleState> // Fingerings for each of the 5 holes
)

/**
 * Shakuhachi pitch database based on the pitch guide
 */
object ShakuhachiPitchDatabase {

    fun getPitches(lengthShaku: Double, register: ShakuhachiRegister): List<ShakuhachiPitch> {
        val registerShifts = mapOf(
            ShakuhachiRegister.OTSU to 0,
            ShakuhachiRegister.KAN to 12,
            ShakuhachiRegister.DAI_KAN to 19,
        )
        val registerShift = registerShifts[register]!!;

        // Reference: 1.8 shaku is D4
        val refLength = 1.8
        val refFrequency = 293.66 // Frequency of D4

        // Calculate frequency: f1 * L1 = f2 * L2
        val targetFrequency = (refFrequency * refLength) / lengthShaku

        // Convert frequency to MIDI note number
        // Formula: n = 12 * log2(f / 440) + 69
        val midiNote = (12 * log2(targetFrequency / 440.0) + 69).roundToInt()

        val intervals = mapOf(
            "Ro" to 0,
            "Tsu" to 3,
            "Re" to 5,
            "Chi" to 7,
            "Ri" to 10,
            "I" to 12
        )

        return listOf(
            makePitch(ShakuhachiNote.RO, midiNote, 0, registerShift),
            makePitch(ShakuhachiNote.TSU, midiNote, 3, registerShift),
            makePitch(ShakuhachiNote.RE, midiNote, 5, registerShift),
            makePitch(ShakuhachiNote.CHI, midiNote, 7, registerShift),
            makePitch(ShakuhachiNote.RI, midiNote, 10, registerShift),
            makePitch(ShakuhachiNote.RO_PRIME, midiNote, 12, registerShift),
        )
    }

    fun makePitch(shakuhachiNote: ShakuhachiNote, midiNote: Int, semitones: Int, registerShift: Int): ShakuhachiPitch {
        val noteNames = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

        val currentMidi = midiNote + semitones + registerShift
        val noteName = noteNames[currentMidi % 12]
        val octave = (currentMidi / 12) - 1
        val frequency = getFrequency(noteName, octave)
        val holeStates = getHoleStatesForNote(shakuhachiNote)

        return ShakuhachiPitch(
            shakuhachiNote,
            frequency,
            "$noteName$octave",
            holeStates
        )
    }

    /**
     * Get the hole states (fingerings) for a given Shakuhachi note
     * Based on traditional shakuhachi fingerings:
     * Hole 1: Thumb hole
     * Hole 2: Index finger
     * Hole 3: Middle finger
     * Hole 4: Ring finger
     * Hole 5: Pinky finger
     */
    fun getHoleStatesForNote(note: ShakuhachiNote): List<HoleState> {
        return when (note) {
            // Basic notes - standard fingerings
            ShakuhachiNote.RO -> listOf(
                HoleState.CLOSED,
                HoleState.CLOSED,
                HoleState.CLOSED,
                HoleState.CLOSED,
                HoleState.CLOSED
            )

            ShakuhachiNote.TSU -> listOf(
                HoleState.CLOSED,
                HoleState.CLOSED,
                HoleState.CLOSED,
                HoleState.CLOSED,
                HoleState.OPEN,
            )

            ShakuhachiNote.RE -> listOf(
                HoleState.CLOSED,
                HoleState.CLOSED,
                HoleState.CLOSED,
                HoleState.OPEN,
                HoleState.OPEN,
            )

            ShakuhachiNote.CHI -> listOf(
                HoleState.CLOSED,
                HoleState.CLOSED,
                HoleState.OPEN,
                HoleState.OPEN,
                HoleState.OPEN,
            )

            ShakuhachiNote.RI -> listOf(
                HoleState.CLOSED,
                HoleState.OPEN,
                HoleState.OPEN,
                HoleState.OPEN,
                HoleState.OPEN,
            )

            // Meri (partially closed) variations
            ShakuhachiNote.RO_M -> listOf(
                HoleState.CLOSED,
                HoleState.CLOSED,
                HoleState.CLOSED,
                HoleState.CLOSED,
                HoleState.PARTIALLY_CLOSED,
            )

            ShakuhachiNote.TSU_M -> listOf(
                HoleState.CLOSED,
                HoleState.CLOSED,
                HoleState.CLOSED,
                HoleState.PARTIALLY_CLOSED,
                HoleState.OPEN,
            )

            ShakuhachiNote.RE_M -> listOf(
                HoleState.CLOSED,
                HoleState.CLOSED,
                HoleState.CLOSED,
                HoleState.PARTIALLY_CLOSED,
                HoleState.OPEN,
            )

            ShakuhachiNote.CHI_M -> listOf(
                HoleState.CLOSED,
                HoleState.CLOSED,
                HoleState.PARTIALLY_CLOSED,
                HoleState.OPEN,
                HoleState.OPEN,
            )

            ShakuhachiNote.RI_M -> listOf(
                HoleState.CLOSED,
                HoleState.PARTIALLY_CLOSED,
                HoleState.OPEN,
                HoleState.OPEN,
                HoleState.OPEN,
            )

            // Dai Meri (partially closed) variations
            ShakuhachiNote.TSU_DM -> listOf(
                HoleState.CLOSED,
                HoleState.CLOSED,
                HoleState.PARTIALLY_CLOSED,
                HoleState.PARTIALLY_CLOSED,
                HoleState.OPEN,
            )

            ShakuhachiNote.RI_DM -> listOf(
                HoleState.PARTIALLY_CLOSED,
                HoleState.PARTIALLY_CLOSED,
                HoleState.OPEN,
                HoleState.OPEN,
                HoleState.OPEN,
            )

            // Higher register notes
            ShakuhachiNote.RO_PRIME -> listOf(
                HoleState.OPEN,
                HoleState.OPEN,
                HoleState.OPEN,
                HoleState.CLOSED,
                HoleState.CLOSED
            )

            ShakuhachiNote.RO_PRIME_M -> listOf(
                HoleState.OPEN,
                HoleState.OPEN,
                HoleState.OPEN,
                HoleState.CLOSED,
                HoleState.PARTIALLY_CLOSED,
            )
        }
    }

    fun getFrequency(noteName: String, octave: Int): Float {
        val notes = mapOf(
            "C" to 0, "C#" to 1, "Db" to 1,
            "D" to 2, "D#" to 3, "Eb" to 3,
            "E" to 4,
            "F" to 5, "F#" to 6, "Gb" to 6,
            "G" to 7, "G#" to 8, "Ab" to 8,
            "A" to 9, "A#" to 10, "Bb" to 10,
            "B" to 11
        )

        val noteOffset = notes[noteName]!!
        // Calculate the distance in semitones from A4 (which is Octave 4, Offset 9)
        // The formula for the index of a note is: (12 * octave) + noteOffset
        // A4 index is (12 * 4) + 9 = 57
        val n = (octave * 12 + noteOffset) - 57

        // Frequency formula: f = 440 * 2^(n/12)
        val frequency = 440.0 * 2.0.pow(n / 12.0)

        // Rounding to 2 decimal places for cleaner output
        return (round(frequency * 100) / 100.0).toFloat()
    }

    private val pitchData = ShakuhachiLength.entries.associateWith { length ->
        ShakuhachiRegister.entries.associateWith { register ->
            getPitches(length.value.toDouble(), register)
        }
    }

    /**
     * Get all pitches for a given Shakuhachi length and register
     */
    fun getPitches(length: ShakuhachiLength, register: ShakuhachiRegister): List<ShakuhachiPitch>? {
        return pitchData[length]?.get(register)
    }

    /**
     * Get the closest Shakuhachi pitch for a detected frequency
     */
    fun findClosestPitch(
        frequency: Float,
        length: ShakuhachiLength,
        register: ShakuhachiRegister
    ): Pair<ShakuhachiPitch, Float>? {
        val pitches = getPitches(length, register) ?: return null

        if (pitches.isEmpty()) return null

        // Find the closest pitch by frequency difference
        var closestPitch = pitches[0]
        var minDifference = abs(frequency - closestPitch.frequency)

        for (pitch in pitches) {
            val difference = abs(frequency - pitch.frequency)
            if (difference < minDifference) {
                minDifference = difference
                closestPitch = pitch
            }
        }

        // Calculate how close we are (0 = exact, 1 = far away)
        val proximity = 1.0f - (minDifference / (frequency * 0.1f)).coerceAtMost(1.0f)

        return Pair(closestPitch, proximity.coerceIn(0.0f, 1.0f))
    }

    /**
     * Get surrounding notes for a detected frequency
     * Returns upper note (highest ≤ detected), current note, and lower note (lowest ≥ detected)
     */
    fun findSurroundingPitches(
        frequency: Float,
        length: ShakuhachiLength,
        register: ShakuhachiRegister
    ): Triple<ShakuhachiPitch?, ShakuhachiPitch?, ShakuhachiPitch?>? {
        val pitches = getPitches(length, register) ?: return null
        if (pitches.isEmpty()) return null

        // Sort pitches by frequency to find surrounding notes
        val sortedPitches = pitches.sortedBy { it.frequency }

        var currentNote: ShakuhachiPitch? = null // Closest note

        val closestPair = findClosestPair(frequency, sortedPitches)
        val upperNote = closestPair.first
        val lowerNote = closestPair.second

        // Find current note (closest overall)
        var minDifference = Float.MAX_VALUE
        for (pitch in pitches) {
            val difference = abs(frequency - pitch.frequency)
            if (difference < minDifference) {
                minDifference = difference
                currentNote = pitch
            }
        }

        return Triple(upperNote, currentNote, lowerNote)
    }

    /**
     * Find the closest pair of notes surrounding a target frequency
     */
    private fun findClosestPair(
        targetFrequency: Float,
        sortedPitches: List<ShakuhachiPitch>
    ): Pair<ShakuhachiPitch?, ShakuhachiPitch?> {
        var upperNote: ShakuhachiPitch? = null  // Highest note ≤ target
        var lowerNote: ShakuhachiPitch? = null   // Lowest note ≥ target

        for (pitch in sortedPitches) {
            if (pitch.frequency <= targetFrequency) {
                upperNote = pitch
            } else {
                lowerNote = pitch
                break
            }
        }

        // If all notes are below target, use the highest one as both upper and current
        if (lowerNote == null && upperNote != null) {
            return Pair(upperNote, upperNote)
        }

        // If all notes are above target, use the lowest one as both lower and current  
        if (upperNote == null && lowerNote != null) {
            return Pair(lowerNote, lowerNote)
        }

        // If no notes found at all
        if (upperNote == null && lowerNote == null && sortedPitches.isNotEmpty()) {
            return Pair(sortedPitches[0], sortedPitches[0])
        }

        return Pair(upperNote, lowerNote)
    }

    /**
     * Get all available Shakuhachi lengths
     */
    fun getAllLengths(): List<ShakuhachiLength> = ShakuhachiLength.allLengths

    /**
     * Get all available registers
     */
    fun getAllRegisters(): List<ShakuhachiRegister> = ShakuhachiRegister.allRegisters
}
