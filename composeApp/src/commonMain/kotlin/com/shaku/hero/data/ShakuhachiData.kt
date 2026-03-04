package com.shaku.hero.data

import kotlin.math.abs

/**
 * Data class representing a Shakuhachi note with its frequency and fingerings
 */
data class ShakuhachiPitch(
    val note: ShakuhachiNote,
    val frequency: Float, // in Hz
    val westernNote: String, // Western note equivalent (e.g., "C", "D#", etc.)
    val holeStates: List<HoleState>, // Fingerings for each of the 5 holes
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
    ): List<ShakuhachiPitch> {
        return computePitches(length.value.toDouble(), register)
    }

    fun computePitches(
        lengthShaku: Double, // In shaku
        register: ShakuhachiRegister?,
    ): List<ShakuhachiPitch> {
        val roMidi = ShakuhachiLengthToMidiConverter.lengthToRoMidiNote(shakuToCm(lengthShaku.toFloat()))

        if (register == null) {
            // When no register is specified, get all pitches from all registers
            val allPitches = mutableListOf<ShakuhachiPitch>()
            val frequencyMap = mutableMapOf<Float, ShakuhachiPitch>()

            for (reg in ShakuhachiRegister.allRegisters) {
                val pitchesForRegister =
                    ShakuhachiNote.values().map { note ->
                        val interval = note.intervalFromRo + reg.registerShift
                        val midi = roMidi + interval
                        val westernNote = NoteFrequencyConverter.getWesternNoteNameFromMidi(midi)
                        val freq = NoteFrequencyConverter.midiNoteToFrequency(midi)
                        ShakuhachiPitch(note, freq, westernNote, note.holeStates)
                    }

                for (pitch in pitchesForRegister) {
                    // If frequency already exists, prefer RO over HI
                    if (frequencyMap.containsKey(pitch.frequency)) {
                        val existing = frequencyMap[pitch.frequency]!!
                        if (pitch.note == ShakuhachiNote.RO && existing.note != ShakuhachiNote.RO) {
                            frequencyMap[pitch.frequency] = pitch
                        }
                    } else {
                        frequencyMap[pitch.frequency] = pitch
                    }
                }
            }

            return frequencyMap.values.toList()
        } else {
            // Original behavior when register is specified
            return ShakuhachiNote.values().map { note ->
                val interval = note.intervalFromRo + register.registerShift
                val midi = roMidi + interval
                val westernNote = NoteFrequencyConverter.getWesternNoteNameFromMidi(midi)
                val freq = NoteFrequencyConverter.midiNoteToFrequency(midi)
                ShakuhachiPitch(note, freq, westernNote, note.holeStates)
            }
        }
    }

    /**
     * Get the closest Shakuhachi pitch for a detected frequency
     */
    fun findClosestPitch(
        frequency: Float,
        length: ShakuhachiLength,
        register: ShakuhachiRegister?,
    ): Pair<ShakuhachiPitch, Float>? {
        val pitches = getPitches(length, register) ?: return null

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
        val preferredPitch = closestPitches.firstOrNull { it.note in mainNotes } ?: closestPitches.first()

        // Calculate how close we are (0 = exact, 1 = far away)
        val proximity = 1.0f - (minDifference / (frequency * 0.1f)).coerceAtMost(1.0f)

        return Pair(preferredPitch, proximity.coerceIn(0.0f, 1.0f))
    }

    /**
     * Get surrounding notes for a detected frequency
     * Returns upper note (highest ≤ detected), current note, and lower note (lowest ≥ detected)
     */
    fun findSurroundingPitches(
        frequency: Float,
        length: ShakuhachiLength,
        register: ShakuhachiRegister,
    ): Triple<ShakuhachiPitch?, ShakuhachiPitch?, ShakuhachiPitch?>? {
        val pitches = getPitches(length, register) ?: return null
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

        // Sort pitches by frequency to find surrounding notes
        val sortedPitches = pitches.sortedBy { it.frequency }

        var currentNote: ShakuhachiPitch? = null // Closest note

        val closestPair = findClosestPairWithPreference(frequency, sortedPitches, mainNotes)
        val upperNote = closestPair.first
        val lowerNote = closestPair.second

        // Find current note (closest overall), prefer main notes if equally close
        var minDifference = Float.MAX_VALUE
        val equallyClose = mutableListOf<ShakuhachiPitch>()
        for (pitch in pitches) {
            val difference = abs(frequency - pitch.frequency)
            if (difference < minDifference) {
                minDifference = difference
                equallyClose.clear()
                equallyClose.add(pitch)
            } else if (difference == minDifference) {
                equallyClose.add(pitch)
            }
        }

        // Current note should be the closest overall, but when all notes are on one side,
        // it should match upper/lower to avoid confusion
        currentNote = equallyClose.firstOrNull { it.note in mainNotes } ?: equallyClose.firstOrNull()
        if (currentNote == null || Math.abs(currentNote.frequency - frequency) > 5) {
            currentNote = ShakuhachiPitch(ShakuhachiNote.RO, frequency, "-", emptyList())
        }

        return Triple(upperNote, currentNote, lowerNote)
    }

    /**
     * Find the closest pair of notes surrounding a target frequency
     */
    private fun findClosestPairWithPreference(
        targetFrequency: Float,
        sortedPitches: List<ShakuhachiPitch>,
        mainNotes: Set<ShakuhachiNote>,
    ): Pair<ShakuhachiPitch?, ShakuhachiPitch?> {
        var upperNote: ShakuhachiPitch? = null // Highest note ≤ target
        var lowerNote: ShakuhachiPitch? = null // Lowest note ≥ target

        val equallyCloseUpper = mutableListOf<ShakuhachiPitch>()
        val equallyCloseLower = mutableListOf<ShakuhachiPitch>()

        for (pitch in sortedPitches) {
            if (pitch.frequency <= targetFrequency) {
                if (upperNote == null || pitch.frequency > upperNote.frequency) {
                    upperNote = pitch
                    equallyCloseUpper.clear()
                    equallyCloseUpper.add(pitch)
                } else if (pitch.frequency == upperNote.frequency) {
                    equallyCloseUpper.add(pitch)
                }
            } else {
                if (lowerNote == null || pitch.frequency < lowerNote.frequency) {
                    lowerNote = pitch
                    equallyCloseLower.clear()
                    equallyCloseLower.add(pitch)
                } else if (pitch.frequency == lowerNote.frequency) {
                    equallyCloseLower.add(pitch)
                }
                break
            }
        }

        // Prefer main notes for upper and lower if available
        val preferredUpper = equallyCloseUpper.firstOrNull { it.note in mainNotes } ?: upperNote
        val preferredLower = equallyCloseLower.firstOrNull { it.note in mainNotes } ?: lowerNote

        // If all notes are below target, use the highest one as both upper and current
        if (preferredLower == null && preferredUpper != null) {
            return Pair(preferredUpper, preferredUpper)
        }

        // If all notes are above target, use the lowest one as both lower and current
        if (preferredUpper == null && preferredLower != null) {
            return Pair(preferredLower, preferredLower)
        }

        // If no notes found at all
        if (preferredUpper == null && preferredLower == null && sortedPitches.isNotEmpty()) {
            return Pair(sortedPitches[0], sortedPitches[0])
        }

        return Pair(preferredUpper, preferredLower)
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
