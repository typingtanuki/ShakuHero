package com.shaku.hero.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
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
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.viewmodel.TunerUiState
import com.shaku.hero.viewmodel.TunerViewModel

/**
 * Tuner screen
 */
@Composable
fun TunerScreen(
    onBack: () -> Unit,
    audioCapture: AudioCapture,
    viewModel: TunerViewModel = remember { TunerViewModel(audioCapture) },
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
                        Text("Length:", modifier = Modifier.width(80.dp))
                        Spacer(modifier = Modifier.width(8.dp))

                        Box {
                            Button(
                                onClick = { isLengthDropdownExpanded = true },
                                colors =
                                    ButtonDefaults.buttonColors(
                                        backgroundColor = MaterialTheme.colors.surface,
                                        contentColor = MaterialTheme.colors.onSurface,
                                    ),
                                border = ButtonDefaults.outlinedBorder,
                            ) {
                                Text(uiState.selectedLength.value.toString())
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                            }

                            DropdownMenu(
                                expanded = isLengthDropdownExpanded,
                                onDismissRequest = { isLengthDropdownExpanded = false },
                            ) {
                                ShakuhachiPitchDatabase.getAllLengths().forEach { length ->
                                    DropdownMenuItem(onClick = {
                                        isLengthDropdownExpanded = false
                                        viewModel.setLength(length)
                                    }) {
                                        Text(length.value.toString())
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
                                colors =
                                    ButtonDefaults.buttonColors(
                                        backgroundColor = MaterialTheme.colors.surface,
                                        contentColor = MaterialTheme.colors.onSurface,
                                    ),
                                border = ButtonDefaults.outlinedBorder,
                            ) {
                                Text(uiState.selectedRegister.label)
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                            }

                            DropdownMenu(
                                expanded = isRegisterDropdownExpanded,
                                onDismissRequest = { isRegisterDropdownExpanded = false },
                            ) {
                                ShakuhachiPitchDatabase.getAllRegisters().forEach { register ->
                                    DropdownMenuItem(onClick = {
                                        isRegisterDropdownExpanded = false
                                        viewModel.setRegister(register)
                                    }) {
                                        Text(register.label)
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

            Spacer(modifier = Modifier.height(16.dp))

            // Status messages
            Surface(
                elevation = 2.dp,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Status:", style = MaterialTheme.typography.subtitle2.copy(fontWeight = FontWeight.Bold))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        uiState.statusMessage,
                        style = MaterialTheme.typography.body2,
                        color = if (uiState.isListening) MaterialTheme.colors.primary else MaterialTheme.colors.onSurface,
                    )
                }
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
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
            ) {
                TunerScaleCanvas(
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

/**
 * Canvas for drawing the tuner scale with notes and pitch indicator
 */
@Composable
fun TunerScaleCanvas(
    uiState: TunerUiState,
    modifier: Modifier = Modifier,
) {
    // Extract colors from MaterialTheme before entering drawScope
    val surfaceColor = MaterialTheme.colors.onSurface
    val primaryColor = MaterialTheme.colors.primary
    val textMeasurer = rememberTextMeasurer()

    Canvas(modifier = modifier) {
        val canvasWidth = size.width
        val canvasHeight = size.height

        // Extend the scale to include 2 blank intervals above HI and below RO
        val extraIntervals = 2
        val verticalPadding = 32f

        // Draw the scale line (center horizontal line)
        drawLine(
            color = surfaceColor.copy(alpha = 0.3f),
            start = Offset(canvasWidth / 2, verticalPadding),
            end = Offset(canvasWidth / 2, canvasHeight - verticalPadding),
            strokeWidth = 4f,
        )

        // Use all notes (main, meri, dai meri) for ticks and labels
        val allNotes = ShakuhachiNote.allNotes.sortedBy { it.intervalFromRo }

        val minInterval = allNotes.minOf { it.intervalFromRo } - extraIntervals
        val maxInterval = allNotes.maxOf { it.intervalFromRo } + extraIntervals
        val intervalRange = maxInterval - minInterval

        val semiToneTickLength = 8f
        val mainNoteTickLength = 20f

        // Main notes for highlighting
        val mainNotesSet =
            setOf(
                ShakuhachiNote.RO,
                ShakuhachiNote.TSU,
                ShakuhachiNote.RE,
                ShakuhachiNote.CHI,
                ShakuhachiNote.RI,
                ShakuhachiNote.HI,
            )

        // Draw all notes (main, meri, dai meri)
        allNotes.forEachIndexed { index, note ->
            val normalizedInterval = (note.intervalFromRo - minInterval).toFloat() / intervalRange
            val yPosition = canvasHeight - verticalPadding - (normalizedInterval * (canvasHeight - 2 * verticalPadding))

            val isMain = note in mainNotesSet

            val tickLength = if (isMain) mainNoteTickLength else semiToneTickLength
            val tickColor = if (isMain) primaryColor else surfaceColor.copy(alpha = 0.7f)
            val tickStroke = if (isMain) 3f else 1.5f

            val startX = canvasWidth / 2 - tickLength
            val endX = canvasWidth / 2 + tickLength

            // Draw tick
            drawLine(
                color = tickColor,
                start = Offset(startX, yPosition),
                end = Offset(endX, yPosition),
                strokeWidth = tickStroke,
            )

            // Draw label for all notes
            val textLayoutResult = textMeasurer.measure(note.label)
            drawText(
                color = tickColor,
                textLayoutResult = textLayoutResult,
                topLeft =
                    Offset(
                        x = endX + 8f,
                        y = yPosition - (textLayoutResult.size.height / 2),
                    ),
            )
        }

        // Draw pitch mark if listening and pitch detected
        if (uiState.isListening && uiState.detectedPitch != null) {
            // Calculate pitch position based on frequency
            val availablePitches = uiState.availablePitches

            if (availablePitches.isNotEmpty()) {
                val minFreq = availablePitches.minOf { it.frequency }
                val maxFreq = availablePitches.maxOf { it.frequency }
                val detectedFreq = uiState.detectedPitch.frequency

                // Map frequency to position (invert so higher frequencies are lower on screen)
                val normalized =
                    if (minFreq >= maxFreq) {
                        0.5f
                    } else {
                        (detectedFreq - minFreq) / (maxFreq - minFreq)
                    }

                // Map pitch position to the extended interval range (including extraIntervals)
                val pitchInterval = minInterval + normalized * intervalRange
                val pitchNorm = (pitchInterval - minInterval).toFloat() / intervalRange
                val unclampedPitchPosition = canvasHeight - verticalPadding - (pitchNorm * (canvasHeight - 2 * verticalPadding))
                // Clamp to canvas
                val pitchPosition = unclampedPitchPosition.coerceIn(0f, canvasHeight)

                // Calculate color based on proximity to nearest semi-tone
                val pitchColor = calculatePitchColor(uiState.pitchProximity)

                // Draw the pitch mark (longer horizontal line)
                drawLine(
                    color = pitchColor,
                    start = Offset(canvasWidth / 2 - 40f, pitchPosition),
                    end = Offset(canvasWidth / 2 + 40f, pitchPosition),
                    strokeWidth = 5f,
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
