package com.shaku.hero

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.ui.Modifier
import com.shaku.hero.audio.TonePlayerAndroid
import com.shaku.hero.audio.createAndroidAudioCapture
import com.shaku.hero.ui.AndroidShakuHeroApp

class MainActivity : ComponentActivity() {
    private var audioCapture: com.shaku.hero.audio.AudioCapture? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize context holder for MIDI file access
        AndroidContextHolder.initialize(applicationContext)

        // Initialize TonePlayerAndroid with context for SoundPool support
        TonePlayerAndroid.init(this)

        // Create audio capture with Android context (lazy initialization)
        audioCapture = createAndroidAudioCapture(applicationContext)

        setContent {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colors.background,
            ) {
                AndroidShakuHeroApp(audioCapture!!)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Handle configuration changes (orientation, screen size, etc.)
        // The Compose UI will automatically recompose with the new configuration
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // Save any critical state here if needed
    }
}
