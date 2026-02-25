package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Debug test to check western note names
 */
class DebugWesternNotesTest {
    @Test
    fun debugWesternNoteNames() {
        val length = ShakuhachiLength.L_1_8
        val register = ShakuhachiRegister.OTSU

        val testFreqs = listOf(294.0f, 311.0f, 330.0f, 349.0f, 466.0f, 587.0f)
        testFreqs.forEach { freq ->
            val result = ShakuhachiPitchDatabase.findClosestPitch(freq, length, register)
            if (result != null) {
                val (pitch, proximity) = result
                assertEquals(1.0f, proximity)
            }
        }
    }
}
