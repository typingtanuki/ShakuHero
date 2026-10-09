package com.shaku.hero.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.shaku.hero.ui.theme.ShakuHeroTheme

/**
 * Android-specific application entry point that uses Android back button handling
 */
@Composable
fun AndroidShakuHeroApp() {
  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

  ShakuHeroTheme {
    Surface(
      modifier = Modifier.fillMaxSize(),
      color = MaterialTheme.colors.background,
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        AndroidNavigation(
          onRequestMicrophonePermission = {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
          },
        )
      }
    }
  }
}
