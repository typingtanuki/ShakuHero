package com.shaku.hero

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.ui.Modifier
import com.shaku.hero.audio.createAndroidAudioCapture
import com.shaku.hero.ui.ShakuHeroApp

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize context holder for MIDI file access
        AndroidContextHolder.initialize(applicationContext)

        // Create audio capture with Android context
        val audioCapture = createAndroidAudioCapture(applicationContext)

        setContent {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colors.background
            ) {
                ShakuHeroApp(audioCapture)
            }
        }
    }
}
