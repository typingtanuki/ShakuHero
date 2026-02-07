package com.shaku.hero

import androidx.compose.ui.window.ComposeUIViewController
import com.shaku.hero.audio.createAudioCapture
import com.shaku.hero.ui.ShakuHeroApp
import com.shaku.hero.viewmodel.TunerViewModel

fun MainViewController(): ComposeUIViewController {
    return ComposeUIViewController {
        // Create audio capture for iOS
        val audioCapture = createAudioCapture()
        
        // Initialize ViewModel
        val tunerViewModel = TunerViewModel(audioCapture)
        
        ShakuHeroApp()
        
        // Note: In a real iOS app, you'd want to manage the ViewModel lifecycle properly
        // This is a simplified version for demonstration
    }
}