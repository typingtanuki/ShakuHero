package com.shaku.hero.audio

/**
 * iOS implementation of AudioCaptureFactory
 */
actual fun createAudioCapture(): AudioCapture {
    return IosAudioCapture()
}
