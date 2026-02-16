package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiPitchDatabase
import kotlin.test.Test

/**
 * Debug test to check western note names
 */
class DebugWesternNotesTest {
    @Test
    fun debugWesternNoteNames() {
        println("=== Debugging Western Note Names ===")

        val length = ShakuhachiLength.L_1_8
        val register = ShakuhachiRegister.OTSU

        val pitches = ShakuhachiPitchDatabase.getPitches(length, register)
        pitches?.forEach { pitch ->
            println("${pitch.note.shortName}: ${pitch.frequency} Hz -> ${pitch.westernNote}")
        }

        // Test the specific frequencies from the test
        val testFreqs = listOf(294.0f, 311.0f, 330.0f, 349.0f, 466.0f, 587.0f)
        println("\n=== Testing specific frequencies ===")
        testFreqs.forEach { freq ->
            val result = ShakuhachiPitchDatabase.findClosestPitch(freq, length, register)
            if (result != null) {
                val (pitch, proximity) = result
                println("$freq Hz -> ${pitch.note.shortName} (${pitch.westernNote}, proximity: $proximity)")
            }
        }
    }
}
