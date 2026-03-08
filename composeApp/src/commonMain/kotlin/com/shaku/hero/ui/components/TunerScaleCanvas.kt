package com.shaku.hero.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.viewmodel.TunerUiState

/**
 * Canvas for drawing the tuner scale with notes and pitch indicator
 */
@Composable
fun tunerScaleCanvas(
    uiState: TunerUiState,
    modifier: Modifier = Modifier,
) {
    // Extract colors from MaterialTheme before entering drawScope
    val surfaceColor = androidx.compose.material.MaterialTheme.colors.onSurface
    val primaryColor = androidx.compose.material.MaterialTheme.colors.primary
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
                val pitchNorm = (pitchInterval - minInterval) / intervalRange
                val unclampedPitchPosition =
                    canvasHeight - verticalPadding - (pitchNorm * (canvasHeight - 2 * verticalPadding))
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
