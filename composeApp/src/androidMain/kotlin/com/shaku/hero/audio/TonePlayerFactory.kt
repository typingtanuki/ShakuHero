package com.shaku.hero.audio

actual object TonePlayerFactory {
    actual fun create(): TonePlayer {
        return TonePlayerAndroid()
    }
}
