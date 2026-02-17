package com.shaku.hero.audio

/**
 * Stub implementation of TonePlayer for iOS.
 * Does nothing (no sound playback).
 */
class TonePlayerIos : TonePlayer {
    override fun playTone(frequency: Float, durationMs: Long, volume: Float) {
        // No-op: iOS playback not implemented yet
    }

    override fun stopTone() {
        // No-op
    }
}
