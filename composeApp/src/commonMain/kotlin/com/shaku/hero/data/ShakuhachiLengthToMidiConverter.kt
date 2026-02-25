package com.shaku.hero.data

/**
 * Utility class for converting Shakuhachi lengths to MIDI notes.
 *
 * This provides functions to:
 * 1. Convert a Shakuhachi length (in cm) to the RO note's MIDI number
 * 2. Get the frequency of the RO note for a given length
 * 3. Look up common Shakuhachi lengths and their corresponding notes
 */
object ShakuhachiLengthToMidiConverter {
    /**
     * Map of standard Shakuhachi lengths to their RO (Otsu register) MIDI notes
     * Key: Shakuhachi length in cm
     * Value: RO note as MIDI number
     */
    private val LENGTH_TO_RO_MIDI =
        mapOf(
            40.0f to 67, // 1.3 shaku (40.0 cm) -> G4 (MIDI 67)
            43.0f to 66, // 1.4 shaku (43.0 cm) -> F#4 (MIDI 66)
            46.0f to 65, // 1.5 shaku (46.0 cm) -> F4 (MIDI 65)
            48.5f to 64, // 1.6 shaku (48.5 cm) -> E4 (MIDI 64)
            52.0f to 63, // 1.7 shaku (52.0 cm) -> Eb4 (MIDI 63)
            54.5f to 62, // 1.8 shaku (54.5 cm) -> D4 (MIDI 62)
            59.0f to 61, // 1.9 shaku (59.0 cm) -> C#4 (MIDI 61)
            62.5f to 60, // 2.0 shaku (62.5 cm) -> C4 (MIDI 60)
            66.0f to 59, // 2.1 shaku (66.0 cm) -> B3 (MIDI 59)
            70.0f to 58, // 2.3 shaku (70.0 cm) -> Bb3 (MIDI 58)
            75.0f to 57, // 2.4 shaku (75.0 cm) -> A3 (MIDI 57)
            79.5f to 56, // 2.6 shaku (79.5 cm) -> G#3 (MIDI 56)
            82.0f to 55, // 2.7 shaku (82.0 cm) -> G3 (MIDI 55)
            84.0f to 54, // 2.8 shaku (84.0 cm) -> F#3 (MIDI 54)
        )

    /**
     * List of standard Shakuhachi lengths in ascending order
     */
    val STANDARD_LENGTHS =
        listOf(
            40.0f, 43.0f, 46.0f, 48.5f, 52.0f, 54.5f,
            59.0f, 62.5f, 66.0f, 70.0f, 75.0f, 79.5f, 84.0f,
        )

    /**
     * Convert a Shakuhachi length to the RO note's MIDI number.
     *
     * @param length The Shakuhachi length in cm
     * @return MIDI note number for the RO note (Otsu register)
     */
    fun lengthToRoMidiNote(length: Float): Int {
        // Find the closest standard length
        val closestLength = findClosestStandardLength(length)
        return LENGTH_TO_RO_MIDI[closestLength]
            ?: throw IllegalArgumentException("No RO MIDI note defined for length: $length cm")
    }

    /**
     * Convert a Shakuhachi length to the RO note's frequency in Hz.
     *
     * @param length The Shakuhachi length in cm
     * @return Frequency in Hz for the RO note (Otsu register)
     */
    fun lengthToRoFrequency(length: Float): Float {
        // Find the closest standard length
        val midi = lengthToRoMidiNote(length)
        return NoteFrequencyConverter.midiNoteToFrequency(midi)
    }

    /**
     * Get the RO note name (e.g., "D3", "G2") for a given Shakuhachi length.
     *
     * @param length The Shakuhachi length in cm
     * @return Note name in format "NOTE OCTAVE" (e.g., "D3", "G2")
     */
    fun lengthToRoNote(length: Float): String {
        val midiNote = lengthToRoMidiNote(length)
        return NoteFrequencyConverter.midiNoteToNote(midiNote)
    }

    /**
     * Get the RO frequency in Hz for a given Shakuhachi length.
     *
     * @param length The Shakuhachi length in cm
     * @return Frequency in Hz
     */
    fun getRoFrequency(length: Float): Float {
        return lengthToRoFrequency(length)
    }

    /**
     * Get all standard Shakuhachi lengths with their RO notes and frequencies.
     *
     * @return List of tuples containing (length, noteName, frequency)
     */
    fun getAllStandardLengths(): List<Triple<Float, String, Float>> {
        return STANDARD_LENGTHS.map { length ->
            val note = lengthToRoNote(length)
            val freq = lengthToRoFrequency(length)
            Triple(length, note, freq)
        }
    }

    /**
     * Find the closest standard Shakuhachi length to a given length.
     *
     * @param length The Shakuhachi length in cm
     * @return The closest standard length from STANDARD_LENGTHS
     */
    private fun findClosestStandardLength(length: Float): Float {
        if (STANDARD_LENGTHS.isEmpty()) {
            throw IllegalStateException("No standard lengths defined")
        }

        // Find the closest length using binary search approach
        var low = 0
        var high = STANDARD_LENGTHS.size - 1

        while (low <= high) {
            val mid = (low + high) / 2
            val midLength = STANDARD_LENGTHS[mid]

            if (midLength == length) {
                return midLength
            } else if (midLength < length) {
                low = mid + 1
            } else {
                high = mid - 1
            }
        }

        // If exact match not found, return the closest one
        val lowerIndex = if (high >= 0) high else 0
        val upperIndex = if (low < STANDARD_LENGTHS.size) low else STANDARD_LENGTHS.size - 1

        val lowerLength = STANDARD_LENGTHS[lowerIndex]
        val upperLength = STANDARD_LENGTHS[upperIndex]

        return if ((length - lowerLength) <= (upperLength - length)) {
            lowerLength
        } else {
            upperLength
        }
    }
}
