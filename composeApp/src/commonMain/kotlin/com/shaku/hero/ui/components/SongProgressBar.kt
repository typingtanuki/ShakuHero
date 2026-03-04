package com.shaku.hero.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Song progress bar at the very bottom of the screen
 */
@Composable
fun SongProgressBar(
    currentNoteIndex: Int,
    totalNotes: Int,
) {
    LinearProgressIndicator(
        progress = (currentNoteIndex + 1).toFloat() / totalNotes.toFloat(),
        modifier =
            Modifier
                .fillMaxWidth()
                .height(6.dp),
    )
}
