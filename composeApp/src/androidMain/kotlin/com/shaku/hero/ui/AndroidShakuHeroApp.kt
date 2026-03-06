package com.shaku.hero.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.ui.theme.ShakuHeroTheme

/**
 * Android-specific application entry point that uses Android back button handling
 */
@Composable
fun androidShakuHeroApp(audioCapture: AudioCapture) {
    ShakuHeroTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colors.background,
        ) {
            var permissionGranted by remember { mutableStateOf<Boolean?>(null) }
            val context = LocalContext.current

            // Launch a side effect to check permission on first composition
            LaunchedEffect(Unit) {
                permissionGranted =
                    try {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            audioCapture.hasMicrophonePermission()
                        }
                    } catch (e: Exception) {
                        false
                    }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                when (permissionGranted) {
                    null -> {
                        // Optionally show a splash/loading indicator here
                    }

                    true -> {
                        // Use Android-specific navigation with back button support
                        androidNavigation(audioCapture)
                    }

                    false -> {
                        microphonePermissionScreen(
                            onPermissionGranted = {
                                permissionGranted = true
                            },
                            onPermissionDenied = {
                                permissionGranted = false
                            },
                        )
                    }
                }
            }
        }
    }
}
