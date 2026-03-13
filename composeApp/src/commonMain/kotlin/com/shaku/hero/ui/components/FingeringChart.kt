package com.shaku.hero.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shaku.hero.data.ShakuhachiNote

/**
 * Vertical column of hole indicators representing a fingering.
 * Displays holes from top (index 0) to bottom (index 4).
 */
@Composable
fun FingeringChart(
  note: ShakuhachiNote,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.padding(vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    note.holeStates.forEach { state ->
      holeIndicator(state = state)
    }
  }
}
