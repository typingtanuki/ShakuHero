package com.shaku.hero.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.shaku.hero.data.HoleState

/**
 * Hole state indicator (circle, filled circle, or partially filled)
 */
@Composable
fun HoleIndicator(state: HoleState) {
    val color = MaterialTheme.colors.onSurface.copy(alpha = 0.8f)
    val size = 24.dp

    when (state) {
        HoleState.OPEN -> {
            // Open hole - empty circle
            Box(
                modifier =
                    Modifier
                        .size(size)
                        .border(2.dp, color, RoundedCornerShape(50)),
            )
        }

        HoleState.CLOSED -> {
            // Closed hole - filled circle
            Box(
                modifier =
                    Modifier
                        .size(size)
                        .background(color, RoundedCornerShape(50)),
            )
        }

        HoleState.PARTIALLY_CLOSED -> {
            // Partially closed hole - partially filled circle
            Box(
                modifier = Modifier.size(size),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawArc(
                        color = color,
                        startAngle = 0f,
                        sweepAngle = 180f,
                        useCenter = true,
                        size = Size(size.toPx(), size.toPx()),
                    )
                }
            }
        }
    }
}
