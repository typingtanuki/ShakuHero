package com.shaku.hero

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.ui.Modifier
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.di.initKoin
import com.shaku.hero.ui.AndroidShakuHeroApp
import org.koin.android.ext.android.inject
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger

class MainActivity : ComponentActivity() {
  private val tonePlayer: TonePlayer by inject()

  override fun onDestroy() {
    if (isFinishing) tonePlayer.release()
    super.onDestroy()
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    AndroidContextHolder.initialize(this@MainActivity)

    // Initialize Koin if not already started (e.g. by Application class)
    try {
      initKoin {
        androidLogger()
        androidContext(this@MainActivity.applicationContext)
      }
    } catch (e: Exception) {
      // Koin might already be started in some environments or during config changes
    }

    setContent {
      Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colors.background,
      ) {
        AndroidShakuHeroApp()
      }
    }
  }
}
