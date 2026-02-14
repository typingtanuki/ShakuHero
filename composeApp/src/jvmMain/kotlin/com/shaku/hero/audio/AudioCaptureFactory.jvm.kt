package com.shaku.hero.audio

import com.shaku.hero.DesktopAudioCapture

/**
 * JVM/Desktop implementation of the AudioCapture factory
 */
actual fun createAudioCapture(): AudioCapture {
    return DesktopAudioCapture()
}
