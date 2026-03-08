package com.shaku.hero.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.ui.components.shakuhachiDropdownSelector
import com.shaku.hero.ui.components.tunerScaleCanvas
import com.shaku.hero.viewmodel.TunerViewModel

/**
 * Tuner screen
 */
@Composable
fun tunerScreen(
    onBack: () -> Unit,
    audioCapture: AudioCapture,
    viewModel: TunerViewModel = remember { TunerViewModel(audioCapture) },
) {
    val uiState by viewModel.uiState.collectAsState()

    // Clean up when screen is disposed (e.g., navigating away)
    DisposableEffect(Unit) {
        onDispose {
            viewModel.cleanup()
        }
    }

    // New tuner layout with 2 columns
    Row(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(16.dp),
    ) {
        // Left column: User settings
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxHeight(),
        ) {
            // Header with back button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "Tuner Mode",
                    style = MaterialTheme.typography.h5.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Shakuhachi settings
            Surface(
                elevation = 4.dp,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Shakuhachi Settings",
                        style = MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.Bold),
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Length selector
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        shakuhachiDropdownSelector(
                            selectedLength = uiState.selectedLength,
                            onLengthChanged = { length: ShakuhachiLength -> viewModel.setLength(length) },
                            selectedRegister = uiState.selectedRegister,
                            onRegisterChanged = { register: ShakuhachiRegister -> viewModel.setRegister(register) },
                            showRegister = true,
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Start/stop recording button
            Button(
                onClick = {
                    if (!uiState.isListening) {
                        viewModel.startTuning()
                    } else {
                        viewModel.stopTuning()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors =
                    ButtonDefaults.buttonColors(
                        backgroundColor =
                            if (uiState.isListening) {
                                MaterialTheme.colors.error.copy(alpha = 0.8f)
                            } else {
                                MaterialTheme.colors.primary
                            },
                    ),
            ) {
                Text(
                    if (uiState.isListening) "Stop Recording" else "Start Recording",
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        }

        Spacer(modifier = Modifier.width(16.dp))

        // Right column: The scale
        Column(
            modifier =
                Modifier
                    .weight(2f)
                    .fillMaxHeight(),
        ) {
            Text("Scale", style = MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.Bold))
            Spacer(modifier = Modifier.height(8.dp))

            // Scale canvas with note labels overlay
            androidx.compose.foundation.layout.Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
            ) {
                tunerScaleCanvas(
                    uiState = uiState,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Note information display at bottom of scale
            val upperNoteText =
                if (!uiState.isListening) {
                    "-"
                } else {
                    uiState.upperNote?.let { "${it.name} (${it.frequency.toInt()} Hz)" } ?: "-"
                }

            val currentNoteText =
                if (!uiState.isListening) {
                    "-"
                } else {
                    uiState.currentNote?.let { "${it.name} (${it.frequency.toInt()} Hz)" } ?: "-"
                }

            val lowerNoteText =
                if (!uiState.isListening) {
                    "-"
                } else {
                    uiState.lowerNote?.let { "${it.name} (${it.frequency.toInt()} Hz)" } ?: "-"
                }

            Surface(
                elevation = 2.dp,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    // Upper note
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Upper:", style = MaterialTheme.typography.caption)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            upperNoteText,
                            style = MaterialTheme.typography.body2,
                            color = MaterialTheme.colors.primary,
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Current note
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Current:", style = MaterialTheme.typography.caption)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            currentNoteText,
                            style = MaterialTheme.typography.body2,
                            color = MaterialTheme.colors.primary,
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Lower note - for now, same as current until we implement proper note finding
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Lower:", style = MaterialTheme.typography.caption)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            lowerNoteText,
                            style = MaterialTheme.typography.body2,
                            color = MaterialTheme.colors.primary,
                        )
                    }
                }
            }
        }
    }
}
