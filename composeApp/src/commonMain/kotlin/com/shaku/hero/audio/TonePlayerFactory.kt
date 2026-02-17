package com.shaku.hero.audio

/**
 * Cross-platform factory for TonePlayer.
 * Use TonePlayerFactory.create() to obtain the correct implementation for the current platform.
 */
expect object TonePlayerFactory {
    fun create(): TonePlayer
}
