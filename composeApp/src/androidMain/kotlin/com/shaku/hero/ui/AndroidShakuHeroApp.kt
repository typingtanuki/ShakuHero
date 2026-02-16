package com.shaku.hero.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.ui.theme.ShakuHeroTheme

/**
 * Android-specific application entry point that uses Android back button handling
 */
@Composable
fun AndroidShakuHeroApp(audioCapture: AudioCapture) {
    ShakuHeroTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colors.background,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Use Android-specific navigation with back button support
                AndroidNavigation(audioCapture)
            }
        }
    }
}
