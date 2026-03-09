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

    private var atariRemainingSamples: Int = 0
    private val atariDurationSamples = (sampleRate * 0.03f).toInt() // 30ms atari

    private var currentFreqFactor: Float = 1.0f
    private var currentVolumeFactor: Float = 1.0f

    /**
     * Triggers a brief pitch drop and volume dip to simulate a shakuhachi 'atari'.
     */
    fun triggerAtari() {
        atariRemainingSamples = atariDurationSamples
    }

    /**
     * Generates the next sample.
     * Returns a value between -1.0 and 1.0.
     */
    fun nextSample(): Double {
        // Update main envelope
        if (isNoteActive) {
            envelopeValue = (envelopeValue + 0.005f).coerceAtMost(1f)
        } else {
            envelopeValue = (envelopeValue - 0.005f).coerceAtLeast(0f)
        }

        if (envelopeValue <= 0f && !isNoteActive) {
            phase = 0.0
            atariRemainingSamples = 0
            return 0.0
        }

        // Calculate target factors for Atari
        val targetFreqF = if (atariRemainingSamples > 0) 0.94f else 1.0f
        val targetVolF = if (atariRemainingSamples > 0) 0.7f else 1.0f
        
        // Glide factors to prevent "cracking" (clicks) by smoothing transitions
        currentFreqFactor += (targetFreqF - currentFreqFactor) * 0.1f
        currentVolumeFactor += (targetVolF - currentVolumeFactor) * 0.1f

        if (atariRemainingSamples > 0) {
            atariRemainingSamples--
        }

        val freq = targetFrequency * currentFreqFactor

        // Complex signal: Sine + 1st harmonic for a richer, more shakuhachi-like sound
        val signal = sin(phase) + 0.1 * sin(phase * 2.0)
        val sample = (signal / 1.1) * envelopeValue * targetVolume * currentVolumeFactor

        // Update phase
        phase += 2.0 * PI * freq / sampleRate
        if (phase > 2.0 * PI) phase -= 2.0 * PI

        return sample
    }
}
