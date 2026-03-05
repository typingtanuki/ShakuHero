package com.shaku.hero.audio

actual object TonePlayerFactory {
    actual fun create(): TonePlayer {
        val lowLatencyPlayer = LowLatencyTonePlayerAndroid()
        return TonePlayerWrapper(lowLatencyPlayer)
    }
}
