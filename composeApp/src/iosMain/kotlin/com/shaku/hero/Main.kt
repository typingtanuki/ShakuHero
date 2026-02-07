package com.shaku.hero

import androidx.compose.ui.window.ComposeUIViewController
import com.shaku.hero.audio.createAudioCapture
import com.shaku.hero.ui.ShakuHeroApp
import com.shaku.hero.viewmodel.TunerViewModel

fun MainViewController(): ComposeUIViewController {
    return ComposeUIViewController {
        // Create audio capture
        val audioCapture = createAudioCapture()

        ShakuHeroApp(audioCapture)
    }
}
