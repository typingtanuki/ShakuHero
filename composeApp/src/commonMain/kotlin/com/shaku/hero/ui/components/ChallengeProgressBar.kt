package com.shaku.hero.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Challenge mode progress bar showing note accuracy overview
 * Shows chunks for each note/pause with color coding:
 * - Green: perfect match (90%+)
 * - Yellow: partial match (90%+)
 * - Red: miss (90%+)
 */
@Composable
fun ChallengeProgressBar(
  noteAccuracy: Map<Int, Float>, // Map of note index to accuracy percentage (0-1)
  totalNotes: Int,
  currentNoteIndex: Int,
) {
  if (totalNotes <= 0) return

  Canvas(
    modifier =
      Modifier
        .fillMaxWidth()
        .height(10.dp),
  ) {
    val chunkWidth = size.width / totalNotes

    // Draw all note chunks
    for (noteIndex in 0 until totalNotes) {
      val accuracy = noteAccuracy[noteIndex]
      val color =
        when {
          accuracy == null -> Color.Black // Unplayed notes are black
          accuracy >= 0.9f -> Color.Green
          accuracy >= 0.5f -> Color.Yellow
          else -> Color.Red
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
        color = Color.Black.copy(alpha = 0.3f),
        topLeft = Offset(indicatorStartX, 0f),
        size = Size(indicatorWidth, size.height),
      )
    }
  }
}
