package com.shaku.hero.data

import kotlin.math.abs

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
    RO_M("Ro (Meru)", "Ro M"),
    TSU("Tsu", "Tsu"),
    TSU_M("Tsu (Meru)", "Tsu M"),
    TSU_DM("Tsu (Dai Meru)", "Tsu DM"),
    RE("Re", "Re"),
    RE_M("Re (Meru)", "Re M"),
    CHI("Chi", "Chi"),
    CHI_M("Chi (Meru)", "Chi M"),
    RI("Ri", "Ri"),
    RI_M("Ri (Meru)", "Ri M"),
    RI_DM("Ri (Dai Meru)", "Ri DM"),
    RO_PRIME("Ro'", "Ro'"),
    RO_PRIME_M("Ro' (Meru)", "Ro' M");
    
    companion object {
        val allNotes: List<ShakuhachiNote> = values().toList()
    }
}

/**
 * Data class representing a Shakuhachi note with its frequency
 */
data class ShakuhachiPitch(
    val note: ShakuhachiNote,
    val frequency: Float, // in Hz
    val westernNote: String // Western note equivalent (e.g., "C", "D#", etc.)
)

/**
 * Shakuhachi pitch database based on the pitch guide
 */
object ShakuhachiPitchDatabase {
    
    // Frequency values from the pitch guide
    private val frequencyMap = mapOf(
        "G" to 392.00f,
        "G#" to 415.30f,
        "A" to 440.00f,
        "A#" to 466.16f,
        "Bb" to 466.16f, // Bb is same as A#
        "B" to 493.88f,
        "C" to 523.25f,
        "C#" to 554.37f,
        "D" to 587.33f,
        "D#" to 622.25f,
        "E" to 659.26f,
        "F" to 698.46f,
        "F#" to 739.99f,
        "G'" to 783.99f,
        "F#'" to 739.99f,
        "F'" to 698.46f,
        "E'" to 659.26f,
        "Eb'" to 622.25f,
        "D'" to 587.33f,
        "C'" to 523.25f,
        "B'" to 493.88f,
        "Bb'" to 466.16f,
        "A'" to 440.00f
    )
    
    // Pitch data from the pitch guide table
    private val pitchData = mapOf(
        ShakuhachiLength.L_1_3 to mapOf(
            ShakuhachiRegister.OTSU to listOf(
                ShakuhachiPitch(ShakuhachiNote.RO, frequencyMap["G"]!!, "G"),
                ShakuhachiPitch(ShakuhachiNote.TSU_DM, frequencyMap["G#"]!!, "G#"),
                ShakuhachiPitch(ShakuhachiNote.TSU_M, frequencyMap["A"]!!, "A"),
                ShakuhachiPitch(ShakuhachiNote.TSU, frequencyMap["Bb"]!!, "Bb"),
                ShakuhachiPitch(ShakuhachiNote.RE_M, frequencyMap["B"]!!, "B"),
                ShakuhachiPitch(ShakuhachiNote.RE, frequencyMap["C"]!!, "C"),
                ShakuhachiPitch(ShakuhachiNote.CHI_M, frequencyMap["C#"]!!, "C#"),
                ShakuhachiPitch(ShakuhachiNote.CHI, frequencyMap["D"]!!, "D"),
                ShakuhachiPitch(ShakuhachiNote.RI_DM, frequencyMap["D#"]!!, "D#"),
                ShakuhachiPitch(ShakuhachiNote.RI_M, frequencyMap["E"]!!, "E"),
                ShakuhachiPitch(ShakuhachiNote.RI, frequencyMap["F"]!!, "F"),
                ShakuhachiPitch(ShakuhachiNote.RO_PRIME_M, frequencyMap["F#"]!!, "F#"),
                ShakuhachiPitch(ShakuhachiNote.RO_PRIME, frequencyMap["G'"]!!, "G'")
            )
        ),
        // Add more lengths and registers as needed...
        // For now, we'll use the same pattern for other lengths
        ShakuhachiLength.L_1_4 to mapOf(
            ShakuhachiRegister.OTSU to listOf(
                ShakuhachiPitch(ShakuhachiNote.RO, frequencyMap["F#"]!!, "F#"),
                ShakuhachiPitch(ShakuhachiNote.TSU_DM, frequencyMap["G"]!!, "G"),
                ShakuhachiPitch(ShakuhachiNote.TSU_M, frequencyMap["G#"]!!, "G#"),
                ShakuhachiPitch(ShakuhachiNote.TSU, frequencyMap["A"]!!, "A"),
                ShakuhachiPitch(ShakuhachiNote.RE_M, frequencyMap["Bb"]!!, "Bb"),
                ShakuhachiPitch(ShakuhachiNote.RE, frequencyMap["B"]!!, "B"),
                ShakuhachiPitch(ShakuhachiNote.CHI_M, frequencyMap["C"]!!, "C"),
                ShakuhachiPitch(ShakuhachiNote.CHI, frequencyMap["C#"]!!, "C#"),
                ShakuhachiPitch(ShakuhachiNote.RI_DM, frequencyMap["D"]!!, "D"),
                ShakuhachiPitch(ShakuhachiNote.RI_M, frequencyMap["D#"]!!, "D#"),
                ShakuhachiPitch(ShakuhachiNote.RI, frequencyMap["E"]!!, "E"),
                ShakuhachiPitch(ShakuhachiNote.RO_PRIME_M, frequencyMap["F"]!!, "F"),
                ShakuhachiPitch(ShakuhachiNote.RO_PRIME, frequencyMap["F#'"]!!, "F#'")
            )
        ),
        // Continue with other lengths...
        // This is a simplified version - in a real app, you'd complete all the data
        ShakuhachiLength.L_1_5 to mapOf(
            ShakuhachiRegister.OTSU to listOf(
                ShakuhachiPitch(ShakuhachiNote.RO, frequencyMap["F"]!!, "F"),
                ShakuhachiPitch(ShakuhachiNote.TSU_DM, frequencyMap["F#"]!!, "F#"),
                ShakuhachiPitch(ShakuhachiNote.TSU_M, frequencyMap["G"]!!, "G"),
                ShakuhachiPitch(ShakuhachiNote.TSU, frequencyMap["G#"]!!, "G#"),
                ShakuhachiPitch(ShakuhachiNote.RE_M, frequencyMap["A"]!!, "A"),
                ShakuhachiPitch(ShakuhachiNote.RE, frequencyMap["Bb"]!!, "Bb"),
                ShakuhachiPitch(ShakuhachiNote.CHI_M, frequencyMap["B"]!!, "B"),
                ShakuhachiPitch(ShakuhachiNote.CHI, frequencyMap["C"]!!, "C"),
                ShakuhachiPitch(ShakuhachiNote.RI_DM, frequencyMap["C#"]!!, "C#"),
                ShakuhachiPitch(ShakuhachiNote.RI_M, frequencyMap["D"]!!, "D"),
                ShakuhachiPitch(ShakuhachiNote.RI, frequencyMap["D#"]!!, "D#"),
                ShakuhachiPitch(ShakuhachiNote.RO_PRIME_M, frequencyMap["E"]!!, "E"),
                ShakuhachiPitch(ShakuhachiNote.RO_PRIME, frequencyMap["F'"]!!, "F'")
            )
        )
        // Add more as needed...
    )
    
    /**
     * Get all pitches for a given Shakuhachi length and register
     */
    fun getPitches(length: ShakuhachiLength, register: ShakuhachiRegister): List<ShakuhachiPitch>? {
        return pitchData[length]?.get(register)
    }
    
    /**
     * Get the closest Shakuhachi pitch for a detected frequency
     */
    fun findClosestPitch(frequency: Float, length: ShakuhachiLength, register: ShakuhachiRegister): Pair<ShakuhachiPitch, Float>? {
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
     * Get all available Shakuhachi lengths
     */
    fun getAllLengths(): List<ShakuhachiLength> = ShakuhachiLength.allLengths
    
    /**
     * Get all available registers
     */
    fun getAllRegisters(): List<ShakuhachiRegister> = ShakuhachiRegister.allRegisters
}