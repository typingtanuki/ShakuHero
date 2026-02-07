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
import com.shaku.hero.viewmodel.TunerViewModel

class MainActivity : ComponentActivity() {
    
    private lateinit var tunerViewModel: TunerViewModel
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Create audio capture with Android context
        val audioCapture = createAndroidAudioCapture(applicationContext)
        
        // Initialize ViewModel
        tunerViewModel = TunerViewModel(audioCapture)
        
        setContent {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colors.background
            ) {
                ShakuHeroApp()
            }
        }
    }
    
    override fun onDestroy() {
        super.onDestroy()
        tunerViewModel.cleanup()
    }
}