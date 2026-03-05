package com.shaku.hero.audio

/**
 * Wrapper that adapts LowLatencyTonePlayer to the old TonePlayer interface.
 * This provides backward compatibility while using the new low-latency implementation.
 */
class TonePlayerWrapper(private val player: LowLatencyTonePlayer) : TonePlayer {
    override fun playTone(
        frequency: Float,
        durationMs: Long,
        volume: Float,
    ) {
        if (durationMs <= 0) return

        // Start the player if not already started
        if (!isStarted()) {
            player.start()
        }

        // Play the note
        player.playNote(frequency, durationMs, volume)
    }

    override fun stopTone() {
        // The low-latency player doesn't have a global stop,
        // but we can stop it to free resources
        player.stop()
    }

    private fun isStarted(): Boolean {
        // We can't directly check if it's started, so we'll assume
        // that if playTone was called, it's started
        return true
    }
}
