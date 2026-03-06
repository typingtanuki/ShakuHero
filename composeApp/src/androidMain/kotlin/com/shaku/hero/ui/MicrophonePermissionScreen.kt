package com.shaku.hero.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Button
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun microphonePermissionScreen(
    onPermissionGranted: () -> Unit,
    onPermissionDenied: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var permissionRequested by remember { mutableStateOf(false) }
    var permissionGranted by remember { mutableStateOf(false) }

    val launcher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) { isGranted ->
            permissionRequested = true
            permissionGranted = isGranted
            if (isGranted) {
                onPermissionGranted()
            } else {
                onPermissionDenied?.invoke()
            }
        }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colors.background,
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "Microphone Access Needed",
                    style = MaterialTheme.typography.h5,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "This app requires access to your microphone to function properly. Please grant microphone permission.",
                    style = MaterialTheme.typography.body1,
                )
                Spacer(modifier = Modifier.height(32.dp))
                Button(
                    onClick = {
                        launcher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                ) {
                    Text("Access Microphone")
                }
                if (permissionRequested && !permissionGranted) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Microphone permission is required to use this app.",
                        color = MaterialTheme.colors.error,
                        style = MaterialTheme.typography.body2,
                    )
                }
            }
        }
    }
}
