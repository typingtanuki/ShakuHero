package com.shaku.hero.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.viewmodel.TunerViewModel
import com.shaku.hero.viewmodel.TunerUiState

/**
 * Tuner screen
 */
@Composable
fun TunerScreen(
    onBack: () -> Unit,
    audioCapture: AudioCapture,
    viewModel: TunerViewModel = remember { TunerViewModel(audioCapture) }
) {
    val uiState by viewModel.uiState.collectAsState()

    // Extract colors for use throughout the screen
    val primaryColor = MaterialTheme.colors.primary

    // Clean up when screen is disposed (e.g., navigating away)
    DisposableEffect(Unit) {
        onDispose {
            viewModel.cleanup()
        }
    }

    var isLengthDropdownExpanded by remember { mutableStateOf(false) }
    var isRegisterDropdownExpanded by remember { mutableStateOf(false) }

    // New tuner layout with 2 columns
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Left column: User settings
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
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
                                Text(uiState.selectedLength.displayName)
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                            }

                            DropdownMenu(
                                expanded = isLengthDropdownExpanded,
                                onDismissRequest = { isLengthDropdownExpanded = false }
                            ) {
                                ShakuhachiPitchDatabase.getAllLengths().forEach { length ->
                                    DropdownMenuItem(onClick = {
                                        isLengthDropdownExpanded = false
                                        viewModel.setLength(length);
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
                                Text(uiState.selectedRegister.displayName)
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                            }

                            DropdownMenu(
                                expanded = isRegisterDropdownExpanded,
                                onDismissRequest = { isRegisterDropdownExpanded = false }
                            ) {
                                ShakuhachiPitchDatabase.getAllRegisters().forEach { register ->
                                    DropdownMenuItem(onClick = {
                                        isRegisterDropdownExpanded = false
                                        viewModel.setRegister(register);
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

            // Start/stop recording button
            Button(
                onClick = {
                    if (!uiState.isListening) {
                        viewModel.startTuning();
                    } else {
                        viewModel.stopTuning();
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    backgroundColor = if (uiState.isListening)
                        MaterialTheme.colors.error.copy(alpha = 0.8f)
                    else
                        MaterialTheme.colors.primary
                )
            ) {
                Text(
                    if (uiState.isListening) "Stop Recording" else "Start Recording",
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Status messages
            Surface(
                elevation = 2.dp,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Status:", style = MaterialTheme.typography.subtitle2.copy(fontWeight = FontWeight.Bold))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        uiState.statusMessage,
                        style = MaterialTheme.typography.body2,
                        color = if (uiState.isListening) MaterialTheme.colors.primary else MaterialTheme.colors.onSurface
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(16.dp))

        // Right column: The scale
        Column(
            modifier = Modifier
                .weight(2f)
                .fillMaxHeight()
        ) {
            Text("Scale", style = MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.Bold))
            Spacer(modifier = Modifier.height(8.dp))

            // Scale canvas with note labels overlay
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                TunerScaleCanvas(
                    uiState = uiState,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Note information display at bottom of scale
            val detectedPitch = uiState.detectedPitch

            // Find surrounding notes based on detected pitch and current settings
            val upperNoteText = if (detectedPitch == null || !uiState.isListening) {
                "-"
            } else {
                // For now, we'll calculate this manually since we don't have the full surrounding notes implementation yet
                // This is a temporary solution until we integrate with the viewmodel properly
                val upperFreq = detectedPitch.frequency * 1.05f // Approximate upper note
                "${detectedPitch.name} (${upperFreq.toInt()} Hz)"
            }
            
            val currentNoteText = if (detectedPitch == null || !uiState.isListening) {
                "-"
            } else "${detectedPitch.name} (${detectedPitch.frequency} Hz)";
            
            val lowerNoteText = if (detectedPitch == null || !uiState.isListening) {
                "-"
            } else {
                // For now, we'll calculate this manually since we don't have the full surrounding notes implementation yet
                // This is a temporary solution until we integrate with the viewmodel properly
                val lowerFreq = detectedPitch.frequency * 0.95f // Approximate lower note  
                "${detectedPitch.name} (${lowerFreq.toInt()} Hz)"
            }

            Surface(
                elevation = 2.dp,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    // Upper note
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Upper:", style = MaterialTheme.typography.caption)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            upperNoteText,
                            style = MaterialTheme.typography.body2,
                            color = MaterialTheme.colors.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Current note
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Current:", style = MaterialTheme.typography.caption)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            currentNoteText,
                            style = MaterialTheme.typography.body2,
                            color = MaterialTheme.colors.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Lower note - for now, same as current until we implement proper note finding
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Lower:", style = MaterialTheme.typography.caption)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            lowerNoteText,
                            style = MaterialTheme.typography.body2,
                            color = MaterialTheme.colors.primary
                        )
                    }
                }
            }
        }
    }
}

/**
 * Canvas for drawing the tuner scale with notes and pitch indicator
 */
@Composable
fun TunerScaleCanvas(
    uiState: TunerUiState,
    modifier: Modifier = Modifier
) {
    // Extract colors from MaterialTheme before entering drawScope
    val surfaceColor = MaterialTheme.colors.onSurface
    val primaryColor = MaterialTheme.colors.primary
    val textMeasurer = rememberTextMeasurer()

    Canvas(modifier = modifier) {
        val canvasWidth = size.width
        val canvasHeight = size.height

        // Draw the scale line (center horizontal line)
        drawLine(
            color = surfaceColor.copy(alpha = 0.3f),
            start = Offset(canvasWidth / 2, 0f),
            end = Offset(canvasWidth / 2, canvasHeight),
            strokeWidth = 4f
        )

        // Define the main notes (RO, TSU, RE, CHI, RI, RO')
        val mainNotes = listOf("Ro", "Tsu", "Re", "Chi", "Ri", "Ro'")

        // Calculate positions for each note - evenly spaced vertically
        val totalNotes = 6
        val noteHeight = canvasHeight / (totalNotes + 1) // Add extra space at top and bottom

        // Draw ticks for semi-tones (smaller ticks between main notes)
        // We'll draw semi-tone ticks at intervals between the main notes
        val semiToneTickLength = 8f
        val mainNoteTickLength = 20f

        mainNotes.forEachIndexed { index, noteName ->
            val yPosition = noteHeight * (index + 1)

            // Draw semi-tone ticks between notes (except at the very top and bottom)
            if (index > 0 && index < totalNotes - 1) {
                // Add some intermediate semi-tone positions
                val positionsBetween = listOf(0.3f, 0.7f) // 30% and 70% between notes
                positionsBetween.forEach { position ->
                    val semiToneY = yPosition - noteHeight * (1 - position)
                    drawLine(
                        color = surfaceColor.copy(alpha = 0.2f),
                        start = Offset(canvasWidth / 2 - semiToneTickLength, semiToneY),
                        end = Offset(canvasWidth / 2 + semiToneTickLength, semiToneY),
                        strokeWidth = 1.5f
                    )
                }
            }

            val startX = canvasWidth / 2 - mainNoteTickLength
            val endX = canvasWidth / 2 + mainNoteTickLength

            // Highlighted tick for main notes
            drawLine(
                color = primaryColor,
                start = Offset(startX, yPosition),
                end = Offset(endX, yPosition),
                strokeWidth = 3f
            )

            val textLayoutResult = textMeasurer.measure(noteName)
            drawText(
                color = primaryColor,
                textLayoutResult = textLayoutResult,
                topLeft = Offset(
                    x = endX + 8f, // Add a small margin (8dp) from the end of the line
                    y = yPosition - (textLayoutResult.size.height / 2) // Center text vertically to the line
                )
            )
        }

        // Draw pitch mark if listening and pitch detected
        if (uiState.isListening && uiState.detectedPitch != null) {
            // Calculate pitch position based on frequency
            // We need to map the frequency range to the canvas height
            val availablePitches = uiState.availablePitches

            if (availablePitches.isNotEmpty()) {
                val minFreq = availablePitches.minOf { it.frequency }
                val maxFreq = availablePitches.maxOf { it.frequency }
                val detectedFreq = uiState.detectedPitch.frequency

                // Map frequency to position (invert so higher frequencies are lower on screen)
                val pitchPosition = when {
                    minFreq >= maxFreq -> canvasHeight / 2
                    else -> {
                        val normalized = (detectedFreq - minFreq) / (maxFreq - minFreq)
                        canvasHeight * (1f - normalized.coerceIn(0f, 1f))
                    }
                }

                // Calculate color based on proximity to nearest semi-tone
                val pitchColor = calculatePitchColor(uiState.pitchProximity)

                // Draw the pitch mark (longer horizontal line)
                drawLine(
                    color = pitchColor,
                    start = Offset(canvasWidth / 2 - 40f, pitchPosition),
                    end = Offset(canvasWidth / 2 + 40f, pitchPosition),
                    strokeWidth = 5f
                )
            }
        }
    }
}

/**
 * Calculate color for pitch mark based on proximity to nearest semi-tone
 * Red (bad) -> Yellow (okay) -> Green (good)
 */
private fun calculatePitchColor(proximity: Float): Color {
    return when {
        proximity > 0.8f -> Color.Green
        proximity > 0.5f -> Color(0xFFFFD700) // Gold/yellow
        else -> Color.Red
    }
}
