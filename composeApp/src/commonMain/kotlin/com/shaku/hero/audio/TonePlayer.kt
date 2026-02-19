package com.shaku.hero.audio

/**
 * Interface for playing a tone of a given frequency and duration.
 * Platform-specific implementations should provide actual sound playback.
 */
interface TonePlayer {
    /**
     * Play a tone at the given frequency (Hz) for the specified duration (milliseconds).
     * This should be non-blocking if possible.
     *
     * @param frequency Frequency in Hz
     * @param durationMs Duration in milliseconds
     * @param volume Volume (0.0 to 1.0), optional, default 1.0
     */
    fun playTone(
        frequency: Float,
        durationMs: Long,
        volume: Float = 1.0f,
    )

    /**
     * Stop any currently playing tone.
     */
    fun stopTone()
}
