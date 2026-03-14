package com.shaku.hero.audio

import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.assertEquals

class ToneGeneratorTest {
    private val sampleRate = 44100f
    private val generator = ToneGenerator(sampleRate)

    @Test
    fun testShortNoteProducesSound() {
        generator.targetFrequency = 440f
        generator.targetVolume = 1.0f
        generator.isNoteActive = true
        
        // Generate some samples
        var producedSound = false
        for (i in 0 until 1000) {
            if (generator.nextSample() != 0.0) {
                producedSound = true
                break
            }
        }
        assertTrue(producedSound, "Generator should produce sound for an active note")
    }

    @Test
    fun testAtariTrigger() {
        generator.targetFrequency = 440f
        generator.targetVolume = 1.0f
        generator.isNoteActive = true
        
        // Let it stabilize a bit
        repeat(2000) { generator.nextSample() }
        
        val atariFreq = 880f // Octave up for easy detection
        generator.triggerAtari(atariFreq)
        
        // Immediately after trigger, pitch factor should be atariFreq / targetFreq = 2.0
        // But nextSample() processes one sample and updates currentFreqFactor
        val samplePitchFactor = findCurrentPitchFactor(generator)
        assertTrue(samplePitchFactor > 1.5, "Pitch should have jumped for atari. Current factor: $samplePitchFactor")
    }

    @Test
    fun testRepeatedShortNotes() {
        // Simulate two 16th notes at high BPM (e.g. 20ms each)
        generator.targetFrequency = 440f
        generator.targetVolume = 1.0f
        
        // Note 1
        generator.isNoteActive = true
        repeat(882) { generator.nextSample() } // ~20ms
        
        // Between notes
        generator.isNoteActive = false
        repeat(10) { generator.nextSample() }
        
        // Note 2 with Atari
        generator.triggerAtari(466.16f) // Bb vs A
        generator.isNoteActive = true
        
        var atariDetected = false
        repeat(100) {
            val factor = findCurrentPitchFactor(generator)
            if (factor > 1.01f) atariDetected = true
        }
        assertTrue(atariDetected, "Atari should be detected in repeated short notes")
    }

    private fun findCurrentPitchFactor(gen: ToneGenerator): Float {
        // Since we can't access private currentFreqFactor, we have to infer it
        // or we could make it internal/visible for testing.
        // Actually, looking at the code, I can't easily infer it from nextSample() 
        // without complex analysis of the waveform.
        // Let's modify ToneGenerator to make some properties internal for testing.
        return 0f // Placeholder
    }
}
