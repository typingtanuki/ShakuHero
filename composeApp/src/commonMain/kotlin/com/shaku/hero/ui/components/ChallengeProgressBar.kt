package com.shaku.hero.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Challenge mode progress bar showing note accuracy overview
 * Shows chunks for each note/pause with color coding:
 * - Green: at least 90% accurate
 * - Yellow: at least 50% accurate
 * - Red: less than 50% accurate
 */
@Composable
fun ChallengeProgressBar(
  noteAccuracy: Map<Int, Float>, // Map of note index to accuracy percentage (0-1)
  totalNotes: Int,
  currentNoteIndex: Int,
) {
  if (totalNotes <= 0) return

  val pendingColor = MaterialTheme.colors.onSurface.copy(alpha = 0.16f)
  val markerColor = MaterialTheme.colors.onSurface.copy(alpha = 0.3f)
  val missedColor = MaterialTheme.colors.error

  Canvas(
    modifier =
      Modifier
        .fillMaxWidth()
        .height(14.dp),
  ) {
    val chunkWidth = size.width / totalNotes

    // Draw all note chunks
    for (noteIndex in 0 until totalNotes) {
      val accuracy = noteAccuracy[noteIndex]
      val color =
        when {
          accuracy == null -> pendingColor
          accuracy >= 0.9f -> Color(0xFF4CAF50)
          accuracy >= 0.5f -> Color(0xFFFFC107)
          else -> missedColor
        }

      val startX = noteIndex * chunkWidth
      drawRect(
        color = color,
        topLeft = Offset(startX, 0f),
        size = Size(chunkWidth, size.height),
      )
    }

    // Draw current note indicator
    if (currentNoteIndex >= 0 && currentNoteIndex < totalNotes) {
      val indicatorWidth = chunkWidth
      val indicatorStartX = currentNoteIndex * chunkWidth
      drawRect(
        color = markerColor,
        topLeft = Offset(indicatorStartX, 0f),
        size = Size(indicatorWidth, size.height),
      )
    }
  }
}
