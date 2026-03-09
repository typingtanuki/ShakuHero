package com.shaku.hero.audio

import kotlin.math.PI
import kotlin.math.sin

/**
 * Shared logic for generating shakuhachi-like tones.
 * Manages phase and envelope state.
 */
class ToneGenerator(private val sampleRate: Float) {
    @Volatile
    var targetFrequency: Float = 440f
    @Volatile
    var targetVolume: Float = 0f
    @Volatile
    var isNoteActive: Boolean = false

    private var phase: Double = 0.0
    private var envelopeValue: Float = 0f

    /**
     * Generates the next sample.
     * Returns a value between -1.0 and 1.0.
     */
    fun nextSample(): Double {
        // Update envelope
        if (isNoteActive) {
            envelopeValue = (envelopeValue + 0.01f).coerceAtMost(1f)
        } else {
            envelopeValue = (envelopeValue - 0.005f).coerceAtLeast(0f)
        }

        if (envelopeValue <= 0f) {
            phase = 0.0
            return 0.0
        }

        // Complex signal: Sine + 1st harmonic for a richer, more shakuhachi-like sound
        val signal = sin(phase) + 0.1 * sin(phase * 2.0)
        val sample = (signal / 1.1) * envelopeValue * targetVolume

        // Update phase
        phase += 2.0 * PI * targetFrequency / sampleRate
        if (phase > 2.0 * PI) phase -= 2.0 * PI

        return sample
    }
}
