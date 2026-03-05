package com.shaku.hero.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    dotPosition: String?, // "left" or "right" or none
    dotCount: Int? = null, // Number of dots for long notes
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .height(80.dp)
                .width(56.dp),
    ) {
        // Register label at the top right (absolute)
        if (showRegister && note != null) {
            Text(
                note.register.label,
                fontSize = 10.sp,
                color = MaterialTheme.colors.secondary,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 2.dp, top = 2.dp),
            )
        }

        Text(
            "$duration",
            fontSize = 8.sp,
            color = MaterialTheme.colors.secondary,
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 2.dp),
        )

        // Dot on the left (absolute)
        if (dotPosition == "left") {
            Text(
                "•",
                fontSize = 18.sp,
                color = MaterialTheme.colors.secondary,
                modifier =
                    Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 2.dp),
            )
        }

        // Dot on the right (absolute)
        if (dotPosition == "right") {
            Text(
                "•",
                fontSize = 18.sp,
                color = MaterialTheme.colors.secondary,
                modifier =
                    Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 2.dp),
            )
        }

        // Multiple dots for long notes (displayed below the note)
        dotCount?.let { count ->
            if (count > 1) {
                repeat(count) { index ->
                    Text(
                        "•",
                        fontSize = 12.sp,
                        color = MaterialTheme.colors.secondary.copy(alpha = 0.7f),
                        modifier =
                            Modifier
                                .align(Alignment.Center)
                                .padding(top = (35 + index * 8).dp),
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
                fontSize = 22.sp,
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
                fontSize = 22.sp,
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
                    fontSize = 11.sp,
                    color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f),
                    modifier =
                        Modifier
                            .align(Alignment.Center)
                            .padding(top = 26.dp), // adjust as needed to appear just below mainChar
                )
            }
        }

        // (Duration display moved to separate cards after the note card)

        // --- Finger chart (hidden, code kept for future use) ---
        /*
        note.note.holeStates.forEach { holeState ->
            HoleIndicator(holeState)
            Spacer(modifier = Modifier.height(2.dp))
        }
         */
    }
}
