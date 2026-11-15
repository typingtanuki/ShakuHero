package com.shaku.hero.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.notation.ShakuhachiNoteNotationConverter
import com.shaku.hero.viewmodel.TunerUiState
import kotlin.math.log2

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
    val verticalPadding = 32f

    // Use available pitches for the current register
    val pitches = uiState.availablePitches.sortedBy { it.frequency }
    if (pitches.isEmpty()) return@Canvas

    // Use MIDI notes for linear pitch scale (logarithmic frequency)
    // MIDI = 12 * log2(f / 440) + 69
    val midiNotes = pitches.map { 12.0 * log2(it.frequency.toDouble() / 440.0) + 69.0 }

    val extraIntervals = 2.0
    val minMidi = midiNotes.min() - extraIntervals
    val maxMidi = midiNotes.max() + extraIntervals
    val midiRange = maxMidi - minMidi

    // Draw the scale line (center horizontal line)
    drawLine(
      color = surfaceColor.copy(alpha = 0.3f),
      start = Offset(canvasWidth / 2, verticalPadding),
      end = Offset(canvasWidth / 2, canvasHeight - verticalPadding),
      strokeWidth = 4f,
    )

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

    // Current glyph set from settings
    val glyphSet = uiState.notationSettings?.noteGlyphSet ?: NoteGlyphSet.KINKO_KANA

    // Draw all notes from available pitches
    pitches.forEachIndexed { index, pitch ->
      val midi = midiNotes[index]
      val normalized = (midi - minMidi) / midiRange
      val yPosition =
        canvasHeight - verticalPadding - (normalized * (canvasHeight - 2 * verticalPadding)).toFloat()

      val isMain = pitch.note in mainNotesSet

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

      // Draw label (Shakuhachi + Western)
      val shakuLabel =
        ShakuhachiNoteNotationConverter.getLabel(pitch.note, glyphSet)
      val westernLabel = pitch.westernNote
      val fullLabel = "$shakuLabel ($westernLabel)"

      val textLayoutResult = textMeasurer.measure(fullLabel)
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
      val detectedMidi = 12.0 * log2(uiState.detectedPitch.frequency.toDouble() / 440.0) + 69.0
      val pitchPosition =
        tunerPitchMarkerY(
          detectedMidi = detectedMidi,
          lowestPitchMidi = midiNotes.first(),
          highestPitchMidi = midiNotes.last(),
          minMidi = minMidi,
          midiRange = midiRange,
          canvasHeight = canvasHeight,
          verticalPadding = verticalPadding,
        )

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

internal fun tunerPitchMarkerY(
  detectedMidi: Double,
  lowestPitchMidi: Double,
  highestPitchMidi: Double,
  minMidi: Double,
  midiRange: Double,
  canvasHeight: Float,
  verticalPadding: Float,
): Float =
  when {
    detectedMidi < lowestPitchMidi -> canvasHeight - verticalPadding
    detectedMidi > highestPitchMidi -> verticalPadding
    else -> {
      val normalized = (detectedMidi - minMidi) / midiRange
      canvasHeight - verticalPadding - (normalized * (canvasHeight - 2 * verticalPadding)).toFloat()
    }
  }

/**
 * Calculate color for pitch mark based on proximity to nearest semi-tone
 * Red (bad) -> Yellow (okay) -> Green (good)
 */
private fun calculatePitchColor(proximity: Float): Color =
  when {
    proximity > 0.8f -> Color.Green
    proximity > 0.5f -> Color(0xFFFFD700) // Gold/yellow
    else -> Color.Red
  }
