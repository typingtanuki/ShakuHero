package com.shaku.hero.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

/**
 * Individual note card with hole states
 */
enum class CardType {
    NOTE,
    DURATION,
    PAUSE,
}

/**
 * Note column card for right-to-left hero mode.
 * - Only shows register if showRegister is true.
 * - Only shows first character as main note, overlays extra chars in 1/2 size font.
 * - Shows duration/pause if >= 1s.
 * - Hides finger chart (code kept for future use).
 */
@Composable
fun NoteColumnCard(
    type: CardType,
    note: ShakuhachiNoteWithRegister?,
    duration: Int,
    showRegister: Boolean,
    isCurrent: Boolean,
    isPlayed: Boolean,
    isRepeat: Boolean = false,
    dotPosition: String?,
    dotCount: Int? = null,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .height(60.dp)
                .width(40.dp),
    ) {
        // Kinko duration lines (vertical lines through/beside the note)
        if (type == CardType.NOTE) {
            val lineColor = if (isPlayed) MaterialTheme.colors.onSurface.copy(alpha = 0.3f) else MaterialTheme.colors.onSurface.copy(alpha = 0.85f)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerX = size.width / 2
                if (duration == 2) {
                    // 8th note: 1 vertical line
                    drawLine(
                        color = lineColor,
                        start = Offset(centerX + 10f, 15f),
                        end = Offset(centerX + 10f, size.height - 15f),
                        strokeWidth = 2f
                    )
                } else if (duration == 1) {
                    // 16th note: 2 vertical lines
                    drawLine(
                        color = lineColor,
                        start = Offset(centerX + 7f, 15f),
                        end = Offset(centerX + 7f, size.height - 15f),
                        strokeWidth = 2f
                    )
                    drawLine(
                        color = lineColor,
                        start = Offset(centerX + 13f, 15f),
                        end = Offset(centerX + 13f, size.height - 15f),
                        strokeWidth = 2f
                    )
                }
            }
        }

        // Register label at the top right (absolute)
        if (showRegister && note != null) {
            Text(
                note.register.label,
                fontSize = 9.sp,
                color = MaterialTheme.colors.secondary,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 1.dp, top = 1.dp),
            )
        }

        // Numerical duration (keep for debugging or hybrid view)
        Text(
            "$duration",
            fontSize = 7.sp,
            color = MaterialTheme.colors.secondary.copy(alpha = 0.5f),
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 1.dp),
        )

        // Dot on the left (absolute)
        if (dotPosition == "left") {
            Text(
                "•",
                fontSize = 16.sp,
                color = MaterialTheme.colors.secondary,
                modifier =
                    Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 1.dp),
            )
        }

        // Dot on the right (absolute)
        if (dotPosition == "right") {
            Text(
                "•",
                fontSize = 16.sp,
                color = MaterialTheme.colors.secondary,
                modifier =
                    Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 1.dp),
            )
        }

        // Multiple dots for long notes (displayed below the note)
        dotCount?.let { count ->
            if (count > 1) {
                repeat(count) { index ->
                    Text(
                        "•",
                        fontSize = 10.sp,
                        color = MaterialTheme.colors.secondary.copy(alpha = 0.7f),
                        modifier =
                            Modifier
                                .align(Alignment.Center)
                                .padding(top = (25 + index * 6).dp),
                    )
                }
            }
        }

        // Main note text centered
        val label =
            if (note != null) {
                note.note.label
            } else if (type == CardType.DURATION) {
                "|"
            } else if (type == CardType.PAUSE) {
                "O"
            } else {
                ""
            }
        val mainChar = label.firstOrNull()?.toString() ?: ""
        val extraChars = if (label.length > 1) label.substring(1) else ""

        if (isRepeat) {
            Text(
                ">",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color =
                    when {
                        isCurrent -> MaterialTheme.colors.primary
                        isPlayed -> MaterialTheme.colors.onSurface.copy(alpha = 0.3f)
                        else -> MaterialTheme.colors.onSurface.copy(alpha = 0.85f)
                    },
                modifier = Modifier.align(Alignment.Center),
            )
        } else {
            Text(
                mainChar,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color =
                    when {
                        isCurrent -> MaterialTheme.colors.primary
                        isPlayed -> MaterialTheme.colors.onSurface.copy(alpha = 0.3f)
                        else -> MaterialTheme.colors.onSurface.copy(alpha = 0.85f)
                    },
                modifier = Modifier.align(Alignment.Center),
            )
            // Extra chars (meri) just below the main note, centered and absolutely positioned
            if (extraChars.isNotEmpty()) {
                Text(
                    extraChars,
                    fontSize = 10.sp,
                    color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f),
                    modifier =
                        Modifier
                            .align(Alignment.Center)
                            .padding(top = 22.dp),
                )
            }
        }
    }
}
