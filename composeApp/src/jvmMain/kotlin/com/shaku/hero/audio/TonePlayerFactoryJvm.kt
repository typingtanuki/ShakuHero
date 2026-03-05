package com.shaku.hero.audio

actual object TonePlayerFactory {
    actual fun create(): TonePlayer {
        val lowLatencyPlayer = LowLatencyTonePlayerJvm()
        return TonePlayerWrapper(lowLatencyPlayer)
    }
}
