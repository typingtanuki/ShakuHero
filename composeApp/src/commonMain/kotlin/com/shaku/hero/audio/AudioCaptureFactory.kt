package com.shaku.hero.audio

/**
 * Factory for creating platform-specific AudioCapture implementations
 */
expect fun createAudioCapture(): AudioCapture

/**
 * Factory for creating PitchDetector implementations
 */
fun createPitchDetector(): PitchDetector {
    return SimplePitchDetector()
}

/**
 * Desktop implementation of createAudioCapture
 */
actual fun createAudioCapture(): AudioCapture {
    return com.shaku.hero.DesktopAudioCapture()
}