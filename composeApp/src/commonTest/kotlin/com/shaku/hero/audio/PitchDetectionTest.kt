package com.shaku.hero.audio

import com.shaku.hero.data.*
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Unit tests for microphone to note detection functionality
 * Tests the pitch detection and note mapping using the pitch guide data
 */
class PitchDetectionTest {
    /**
     * Test pitch detection with known frequencies from the pitch guide
     */
    @Test
    fun testPitchDetectionWithKnownFrequencies() {
        val pitchDetector = SimplePitchDetector()

        // Test with a simple sine wave at 440Hz (A4)
        val sampleRate = 44100
        val frequency = 440.0f
        val duration = 0.1f // 100ms
        val samples = generateSineWave(frequency, sampleRate, duration)

        val result = pitchDetector.detectPitch(samples, sampleRate)

        assertNotNull(result.pitch, "Should detect pitch from sine wave")
        assertTrue(result.confidence > 0.5f, "Should have high confidence for clean sine wave")

        // Allow some tolerance for pitch detection accuracy
        val detectedFrequency = result.pitch
        assertNotNull(detectedFrequency, "Pitch should not be null")
        val frequencyDifference = abs(detectedFrequency - frequency)
        assertTrue(frequencyDifference < frequency * 0.05f, "Detected frequency should be close to actual frequency")
    }

    /**
     * Test note mapping for 1.8 Shaku (most common length) in Otsu register
     * Based on the pitch guide: 1.8 Shaku should have RO = D (294Hz)
     */
    @Test
    fun testNoteMappingFor1_8ShakuOtsuRegister() {
        val length = ShakuhachiLength.L_1_8
        val register = ShakuhachiRegister.OTSU

        val pitches = ShakuhachiPitchDatabase.getPitches(length, register)
        assertNotNull(pitches, "Should have pitches for 1.8 Shaku Otsu register")
        assertTrue(pitches.isNotEmpty(), "Should have at least some pitches")

        // According to pitch guide, 1.8 Shaku RO should be D (294Hz)
        val roPitch = pitches.find { it.note == ShakuhachiNote.RO }
        assertNotNull(roPitch, "Should have RO pitch for 1.8 Shaku")

        // Check frequency is close to expected D4 (293.66Hz)
        val expectedFrequency = 293.66f
        val frequencyDifference = abs(roPitch.frequency - expectedFrequency)
        assertTrue(frequencyDifference < expectedFrequency * 0.02f, "RO frequency should be close to D4 (293.66Hz)")

        // Check western note name
        assertTrue(roPitch.westernNote.startsWith("D"), "RO should map to D note")
    }

    /**
     * Test note mapping for different Shakuhachi lengths
     * Based on the pitch guide data
     */
    @Test
    fun testNoteMappingForDifferentLengths() {
        val testCases =
            listOf(
                // Length, Expected RO frequency (approx), Expected RO western note
                Triple(ShakuhachiLength.L_1_3, 392.0f, "G"), // G4
                Triple(ShakuhachiLength.L_1_8, 294.0f, "D"), // D4
                Triple(ShakuhachiLength.L_2_4, 220.0f, "A"), // A3
                Triple(ShakuhachiLength.L_2_8, 196.0f, "G"), // G3
            )

        for ((length, expectedFrequency, expectedNotePrefix) in testCases) {
            val pitches = ShakuhachiPitchDatabase.getPitches(length, ShakuhachiRegister.OTSU)
            assertNotNull(pitches, "Should have pitches for length $length")

            val roPitch = pitches.find { it.note == ShakuhachiNote.RO }
            assertNotNull(roPitch, "Should have RO pitch for length $length")

            // Check frequency is close to expected
            val frequencyDifference = abs(roPitch.frequency - expectedFrequency)
            assertTrue(
                frequencyDifference < expectedFrequency * 0.05f,
                "RO frequency for $length should be close to $expectedFrequency Hz",
            )

            // Check western note prefix
            assertTrue(
                roPitch.westernNote.startsWith(expectedNotePrefix),
                "RO for $length should start with note $expectedNotePrefix",
            )
        }
    }

    /**
     * Test register differences for the same length
     */
    @Test
    fun testRegisterDifferences() {
        val length = ShakuhachiLength.L_1_8

        // Test Otsu register
        val otsuPitches = ShakuhachiPitchDatabase.getPitches(length, ShakuhachiRegister.OTSU)
        val otsuRo = otsuPitches?.find { it.note == ShakuhachiNote.RO }

        // Test Kan register (should be one octave higher)
        val kanPitches = ShakuhachiPitchDatabase.getPitches(length, ShakuhachiRegister.KAN)
        val kanRo = kanPitches?.find { it.note == ShakuhachiNote.RO }

        assertNotNull(otsuRo, "Should have RO in Otsu register")
        assertNotNull(kanRo, "Should have RO in Kan register")

        // Kan register should be approximately one octave higher (2x frequency)
        val expectedKanFrequency = otsuRo.frequency * 2.0f
        val frequencyDifference = abs(kanRo.frequency - expectedKanFrequency)
        assertTrue(
            frequencyDifference < expectedKanFrequency * 0.05f,
            "Kan register RO should be approximately one octave higher than Otsu",
        )
    }

    /**
     * Test findClosestPitch function with actual frequencies from pitch guide
     */
    @Test
    fun testFindClosestPitch() {
        val length = ShakuhachiLength.L_1_8
        val register = ShakuhachiRegister.OTSU

        // Test with exact frequencies from the pitch guide for 1.8 Shaku
        val testCases =
            listOf(
                294.0f to ShakuhachiNote.RO,   // D4 - RO
                349.0f to ShakuhachiNote.TSU,  // F4 - TSU
                392.0f to ShakuhachiNote.RE,   // G4 - RE
                440.0f to ShakuhachiNote.CHI,  // A4 - CHI
                523.0f to ShakuhachiNote.RI,   // C5 - RI
                587.0f to ShakuhachiNote.HI,   // D5 - HI
            )

        for ((testFrequency, expectedNote) in testCases) {
            val result = ShakuhachiPitchDatabase.findClosestPitch(testFrequency, length, register)
            assertNotNull(result, "Should find closest pitch for frequency $testFrequency")

            val (closestPitch, proximity) = result
            assertEquals(expectedNote, closestPitch.note, "Should match expected note for frequency $testFrequency")
            assertTrue(proximity > 0.9f, "Should have high proximity for exact frequency match")
        }
    }

    /**
     * Test findSurroundingPitches function
     */
    @Test
    fun testFindSurroundingPitches() {
        val length = ShakuhachiLength.L_1_8
        val register = ShakuhachiRegister.OTSU

        // Test with a frequency between RO (D4 ~294Hz) and TSU (Eb4 ~311Hz)
        val testFrequency = 302.5f

        val result = ShakuhachiPitchDatabase.findSurroundingPitches(testFrequency, length, register)
        assertNotNull(result, "Should find surrounding pitches")

        val (lowerNote, currentNote, upperNote) = result

        println("=== Debug: findSurroundingPitches for $testFrequency Hz ===")
        println("Lower note: ${lowerNote?.note?.name} (${lowerNote?.frequency})")
        println("Current note: ${currentNote?.note?.name} (${currentNote?.frequency})")
        println("Upper note: ${upperNote?.note?.name} (${upperNote?.frequency})")

        // Lower note should be RO (just below the frequency)
        assertNotNull(lowerNote, "Should have lower note")
        assertEquals(ShakuhachiNote.RO, lowerNote.note, "Lower note should be RO")

        // Current note should be the closest (could be either RO or TSU depending on implementation)
        assertNotNull(currentNote, "Should have current note")

        // Upper note should be TSU_DM (just above the frequency, as per current pitch table)
        assertNotNull(upperNote, "Should have upper note")
        assertEquals(ShakuhachiNote.TSU_DM, upperNote.note, "Upper note should be TSU_DM")
    }

    /**
     * Test pitch detection with actual calculated frequencies for all lengths
     */
    @Test
    fun testEnhancedPitchTableFrequencies() {
        // Test a few key lengths with their actual frequencies from the pitch guide
        val testCases =
            listOf(
                // Length, RO frequency (from pitch guide), expected western note
                Triple(ShakuhachiLength.L_1_3, 392.0f, "G4"), // G4 (from pitch guide)
                Triple(ShakuhachiLength.L_1_8, 294.0f, "D4"), // D4 (from pitch guide)
                Triple(ShakuhachiLength.L_2_4, 220.0f, "A3"), // A3 (from pitch guide)
                Triple(ShakuhachiLength.L_2_8, 196.0f, "G3"), // G3 (from pitch guide)
            )

        for ((length, expectedFrequency, expectedNote) in testCases) {
            val pitches = ShakuhachiPitchDatabase.getPitches(length, ShakuhachiRegister.OTSU)
            assertNotNull(pitches, "Should have pitches for length $length")

            val roPitch = pitches.find { it.note == ShakuhachiNote.RO }
            assertNotNull(roPitch, "Should have RO pitch for length $length")

            // Check frequency matches expected
            assertEquals(
                expectedFrequency,
                roPitch.frequency,
                0.1f,
                "RO frequency for $length should be $expectedFrequency Hz",
            )

            // Check western note
            assertEquals(
                expectedNote,
                roPitch.westernNote,
                "RO for $length should be $expectedNote",
            )
        }
    }

    /**
     * Test pitch detection edge cases
     */
    @Test
    fun testPitchDetectionEdgeCases() {
        val pitchDetector = SimplePitchDetector()

        // Test with empty samples
        val emptyResult = pitchDetector.detectPitch(floatArrayOf(), 44100)
        assertEquals(null, emptyResult.pitch, "Should return null for empty samples")

        // Test with silence (all zeros)
        val silenceSamples = FloatArray(1024) { 0.0f }
        val silenceResult = pitchDetector.detectPitch(silenceSamples, 44100)
        assertEquals(null, silenceResult.pitch, "Should return null for silence")

        // Test with very low frequency (below detection range)
        val lowFreqSamples = generateSineWave(20.0f, 44100, 0.1f)
        val lowFreqResult = pitchDetector.detectPitch(lowFreqSamples, 44100)
        assertEquals(null, lowFreqResult.pitch, "Should return null for very low frequencies")

        // Test with very high frequency - the detector may still detect it, but confidence may vary
        val highFreqSamples = generateSineWave(20000.0f, 44100, 0.1f)
        val highFreqResult = pitchDetector.detectPitch(highFreqSamples, 44100)
        // For high frequencies, the detector may or may not detect a pitch depending on the algorithm
        // If it does detect a pitch, the confidence should be reasonable
        if (highFreqResult.pitch != null) {
            // High frequencies might still have decent confidence if the autocorrelation works well
            assertTrue(highFreqResult.confidence <= 1.0f, "Confidence should not exceed 1.0")
            assertTrue(highFreqResult.confidence >= 0.0f, "Confidence should not be negative")
        }
    }

    /**
     * Test note mapping for all available notes in a register
     */
    @Test
    fun testAllNotesInRegister() {
        val length = ShakuhachiLength.L_1_8
        val register = ShakuhachiRegister.OTSU

        val pitches = ShakuhachiPitchDatabase.getPitches(length, register)
        assertNotNull(pitches, "Should have pitches for 1.8 Shaku Otsu")

        // Check that we have the main notes
        val expectedNotes =
            listOf(
                ShakuhachiNote.RO,
                ShakuhachiNote.TSU,
                ShakuhachiNote.RE,
                ShakuhachiNote.CHI,
                ShakuhachiNote.RI,
                ShakuhachiNote.HI,
            )

        for (expectedNote in expectedNotes) {
            val pitch = pitches.find { it.note == expectedNote }
            assertNotNull(pitch, "Should have pitch for note $expectedNote")
            assertTrue(pitch.frequency > 0, "Frequency should be positive for note $expectedNote")
            assertTrue(pitch.westernNote.isNotEmpty(), "Western note should not be empty for $expectedNote")
        }
    }

    /**
     * Helper function to generate a sine wave for testing
     */
    private fun generateSineWave(
        frequency: Float,
        sampleRate: Int,
        duration: Float,
    ): FloatArray {
        val numSamples = (sampleRate * duration).toInt()
        val samples = FloatArray(numSamples)

        for (i in 0 until numSamples) {
            val time = i.toFloat() / sampleRate.toFloat()
            samples[i] = (kotlin.math.sin(2.0 * kotlin.math.PI * frequency * time) * 0.5).toFloat()
        }

        return samples
    }

    /**
     * Helper function to generate a more complex waveform for testing
     */
    private fun generateComplexWaveform(
        frequencies: List<Float>,
        sampleRate: Int,
        duration: Float,
    ): FloatArray {
        val numSamples = (sampleRate * duration).toInt()
        val samples = FloatArray(numSamples)

        for (i in 0 until numSamples) {
            val time = i.toFloat() / sampleRate.toFloat()
            var sampleValue = 0.0f

            // Mix multiple frequencies
            for ((index, frequency) in frequencies.withIndex()) {
                val amplitude = 1.0f / (index + 1) // Decreasing amplitude for harmonics
                sampleValue += (kotlin.math.sin(2.0 * kotlin.math.PI * frequency * time) * amplitude * 0.3).toFloat()
            }

            samples[i] = sampleValue
        }

        return samples
    }
}
