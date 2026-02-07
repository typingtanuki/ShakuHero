package com.shaku.hero.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedButton
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.viewmodel.TunerViewModel

/**
 * Tuner screen
 */
@Composable
fun TunerScreen(
    onBack: () -> Unit,
    audioCapture: AudioCapture,
    viewModel: TunerViewModel = remember { TunerViewModel(audioCapture) }
) {
    var selectedLength by remember { mutableStateOf(ShakuhachiLength.L_1_8) }
    var selectedRegister by remember { mutableStateOf(ShakuhachiRegister.OTSU) }
    var isLengthDropdownExpanded by remember { mutableStateOf(false) }
    var isRegisterDropdownExpanded by remember { mutableStateOf(false) }
    var isListening by remember { mutableStateOf(false) }
    var detectedPitch by remember { mutableStateOf<Pair<String, Float>?>(null) }
    var targetPitch by remember { mutableStateOf<Pair<String, Float>?>(null) }
    var pitchProximity by remember { mutableStateOf(0.0f) }

    // Get available pitches for selected length and register
    val availablePitches = ShakuhachiPitchDatabase.getPitches(selectedLength, selectedRegister) ?: emptyList()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Header with back button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back")
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                "Tuner Mode",
                style = MaterialTheme.typography.h5.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.weight(1f)
            )
            Icon(Icons.Default.Tune, contentDescription = "Tuner", tint = MaterialTheme.colors.primary)
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Shakuhachi settings
        Surface(
            elevation = 4.dp,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Shakuhachi Settings",
                    style = MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.Bold)
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Length selector
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Length:", modifier = Modifier.width(80.dp))
                    Spacer(modifier = Modifier.width(8.dp))

                    Box {
                        Button(
                            onClick = { isLengthDropdownExpanded = true },
                            colors = ButtonDefaults.buttonColors(
                                backgroundColor = MaterialTheme.colors.surface,
                                contentColor = MaterialTheme.colors.onSurface
                            ),
                            border = ButtonDefaults.outlinedBorder
                        ) {
                            Text(selectedLength.displayName)
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                        }

                        DropdownMenu(
                            expanded = isLengthDropdownExpanded,
                            onDismissRequest = { isLengthDropdownExpanded = false }
                        ) {
                            ShakuhachiPitchDatabase.getAllLengths().forEach { length ->
                                DropdownMenuItem(onClick = {
                                    selectedLength = length
                                    isLengthDropdownExpanded = false
                                }) {
                                    Text(length.displayName)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Register selector
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Register:", modifier = Modifier.width(80.dp))
                    Spacer(modifier = Modifier.width(8.dp))

                    Box {
                        Button(
                            onClick = { isRegisterDropdownExpanded = true },
                            colors = ButtonDefaults.buttonColors(
                                backgroundColor = MaterialTheme.colors.surface,
                                contentColor = MaterialTheme.colors.onSurface
                            ),
                            border = ButtonDefaults.outlinedBorder
                        ) {
                            Text(selectedRegister.displayName)
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                        }

                        DropdownMenu(
                            expanded = isRegisterDropdownExpanded,
                            onDismissRequest = { isRegisterDropdownExpanded = false }
                        ) {
                            ShakuhachiPitchDatabase.getAllRegisters().forEach { register ->
                                DropdownMenuItem(onClick = {
                                    selectedRegister = register
                                    isRegisterDropdownExpanded = false
                                }) {
                                    Text(register.displayName)
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Available notes
        if (availablePitches.isNotEmpty()) {
            Text("Available Notes:", style = MaterialTheme.typography.subtitle2.copy(fontWeight = FontWeight.Bold))
            Spacer(modifier = Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Column {
                    availablePitches.forEachIndexed { index, pitch ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = if (targetPitch?.first == pitch.note.shortName)
                                    MaterialTheme.colors.primary.copy(alpha = 0.2f)
                                else MaterialTheme.colors.surface,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    "${pitch.note.shortName}: ${pitch.westernNote} (${pitch.frequency.toInt()} Hz)",
                                    modifier = Modifier.padding(8.dp),
                                    fontSize = 14.sp
                                )
                            }

                            if (index % 2 == 0) Spacer(modifier = Modifier.width(8.dp))
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Main tuner display
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Microphone control
                Button(
                    onClick = {
                        isListening = !isListening
                        if (isListening) {
                            // Start listening logic would go here
                            // For now, we'll simulate some data
                            targetPitch = availablePitches.firstOrNull()?.let {
                                Pair(it.note.shortName, it.frequency)
                            }
                            viewModel.startTuning();
                        } else {
                            viewModel.stopTuning();
                        }
                    },
                    modifier = Modifier.size(64.dp),
                    shape = CircleShape
                ) {
                    Icon(
                        if (isListening) Icons.Default.Mic else Icons.Default.MicOff,
                        contentDescription = if (isListening) "Stop" else "Start",
                        modifier = Modifier.size(32.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Status text
                Text(
                    if (isListening) "Listening..." else "Press to start tuning",
                    style = MaterialTheme.typography.body1,
                    color = if (isListening) MaterialTheme.colors.primary else MaterialTheme.colors.onSurface.copy(alpha = 0.6f)
                )

                Spacer(modifier = Modifier.height(32.dp))

                // Pitch display
                if (isListening) {
                    if (detectedPitch != null) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Detected:", style = MaterialTheme.typography.body2)
                            Text(
                                "${detectedPitch?.first} (${detectedPitch?.second?.toInt()} Hz)",
                                style = MaterialTheme.typography.h5.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colors.primary
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            // Target pitch
                            targetPitch?.let { target ->
                                Text("Target:", style = MaterialTheme.typography.body2)
                                Text(
                                    "${target.first} (${target.second.toInt()} Hz)",
                                    style = MaterialTheme.typography.h6,
                                    color = MaterialTheme.colors.secondary
                                )

                                Spacer(modifier = Modifier.height(24.dp))

                                // Pitch proximity indicator
                                CircularProgressIndicator(
                                    progress = pitchProximity,
                                    modifier = Modifier.size(80.dp),
                                    color = when {
                                        pitchProximity > 0.8f -> Color.Green
                                        pitchProximity > 0.5f -> Color.Yellow
                                        else -> Color.Red
                                    },
                                    strokeWidth = 8.dp
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    when {
                                        pitchProximity > 0.8f -> "Perfect!"
                                        pitchProximity > 0.5f -> "Close"
                                        else -> "Off target"
                                    },
                                    style = MaterialTheme.typography.body1
                                )
                            }
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(modifier = Modifier.size(48.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Detecting pitch...", style = MaterialTheme.typography.body1)
                        }
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.MusicNote,
                            contentDescription = "Tuner",
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colors.primary.copy(alpha = 0.3f)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "Ready to tune",
                            style = MaterialTheme.typography.body1.copy(
                                color = MaterialTheme.colors.onSurface.copy(alpha = 0.5f)
                            )
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Instructions
        Text(
            "Select your Shakuhachi length and register, then press the microphone button to start tuning.",
            style = MaterialTheme.typography.caption,
            color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
