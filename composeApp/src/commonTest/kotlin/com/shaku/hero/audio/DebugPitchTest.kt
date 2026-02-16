package com.shaku.hero.audio

import com.shaku.hero.data.*
import kotlin.test.Test

/**
 * Debug test to understand the actual frequencies being generated
 */
class DebugPitchTest {
    @Test
    fun debugActualFrequencies() {
        println("=== Debugging Shakuhachi Pitches ===")

        // Test the frequencies that are failing
        val testLengths =
            listOf(
                ShakuhachiLength.L_1_3,
                ShakuhachiLength.L_1_8,
                ShakuhachiLength.L_2_4,
                ShakuhachiLength.L_2_8,
            )

        for (length in testLengths) {
            println("\n--- ${length.displayName} ---")
            val pitches = ShakuhachiPitchDatabase.getPitches(length, ShakuhachiRegister.OTSU)
            if (pitches != null) {
                for (pitch in pitches) {
                    println("${pitch.note.shortName}: ${pitch.frequency} Hz (${pitch.westernNote})")
                }
            }
        }

        // Test findClosestPitch for the failing case
        println("\n=== Testing findClosestPitch for 311Hz ===")
        val length1_8 = ShakuhachiLength.L_1_8
        val result = ShakuhachiPitchDatabase.findClosestPitch(311.0f, length1_8, ShakuhachiRegister.OTSU)
        if (result != null) {
            val (pitch, proximity) = result
            println("Found: ${pitch.note.shortName} at ${pitch.frequency} Hz (proximity: $proximity)")
        } else {
            println("No pitch found")
        }

        // Test all pitches for 1.8 Shaku to see what's available
        println("\n=== All pitches for 1.8 Shaku Otsu ===")
        val allPitches = ShakuhachiPitchDatabase.getPitches(length1_8, ShakuhachiRegister.OTSU)
        allPitches?.forEach { pitch ->
            println("${pitch.note.shortName}: ${pitch.frequency} Hz (${pitch.westernNote})")
        }
    }
}
