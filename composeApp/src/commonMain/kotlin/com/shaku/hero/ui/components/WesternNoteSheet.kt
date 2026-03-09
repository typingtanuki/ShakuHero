package com.shaku.hero.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.shaku.hero.data.NoteFrequencyConverter
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

@Composable
fun westernNoteSheet(
    songNotes: List<ShakuhachiNoteWithRegister>,
    currentNoteIndex: Int,
    selectedLength: ShakuhachiLength,
) {
    val scrollState = rememberScrollState()
    val noteWidth = 45.dp
    val rowHeight = 90.dp
    val density = LocalDensity.current

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
        ) {
            val constraints = this
            val notesPerRow = (constraints.maxWidth / noteWidth).toInt().coerceAtLeast(1)
            val rowCount = (songNotes.size + notesPerRow - 1) / notesPerRow

            // Auto-scroll logic: ensures current note and next 2 notes are visible
            LaunchedEffect(currentNoteIndex, notesPerRow) {
                if (currentNoteIndex >= 0 && notesPerRow > 0) {
                    val firstRow = currentNoteIndex / notesPerRow
                    val lastTargetIndex = (currentNoteIndex + 2).coerceAtMost(songNotes.size - 1)
                    val lastRow = lastTargetIndex / notesPerRow

                    val firstRowTopPx = with(density) { (firstRow * rowHeight.toPx()) }
                    val lastRowBottomPx = with(density) { ((lastRow + 1) * rowHeight.toPx()) }

                    val viewportHeightPx = with(density) { constraints.maxHeight.toPx() }
                    val currentScroll = scrollState.value.toFloat()

                    if (firstRowTopPx < currentScroll) {
                        // Current note is above viewport
                        scrollState.animateScrollTo(firstRowTopPx.toInt())
                    } else if (lastRowBottomPx > currentScroll + viewportHeightPx) {
                        // Next notes are below viewport
                        scrollState.animateScrollTo((lastRowBottomPx - viewportHeightPx).toInt())
                    }
                }
            }

            Box(modifier = Modifier.fillMaxSize().verticalScroll(scrollState)) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                ) {
                    for (rowIndex in 0 until rowCount) {
                        Box(modifier = Modifier.fillMaxWidth().height(rowHeight)) {
                            staffBackground()
                            if (rowIndex == 0) {
                                trebleClef(modifier = Modifier.width(40.dp).fillMaxHeight())
                            }

                            Row(
                                modifier =
                                    Modifier.fillMaxSize()
                                        .padding(start = if (rowIndex == 0) 40.dp else 0.dp),
                            ) {
                                val startIndex = rowIndex * notesPerRow
                                val endIndex = minOf(startIndex + notesPerRow, songNotes.size)

                                for (i in startIndex until endIndex) {
                                    val note = songNotes[i]
                                    val isCurrent = i == currentNoteIndex
                                    val isPlayed = i < currentNoteIndex

                                    val pitch =
                                        ShakuhachiPitchDatabase.getPitches(
                                            selectedLength,
                                            note.register,
                                        )
                                            .find { it.note == note.note }

                                    val midiNote =
                                        if (pitch != null) {
                                            NoteFrequencyConverter.frequencyToMidiNote(pitch.frequency)
                                        } else {
                                            60
                                        }

                                    noteOrPauseOnStaff(
                                        midiNote = midiNote,
                                        noteDuration = note.noteDuration,
                                        isCurrent = isCurrent,
                                        isPlayed = isPlayed,
                                        modifier = Modifier.width(noteWidth).fillMaxHeight(),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        commonVerticalScrollbar(
            scrollState = scrollState,
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
        )
    }
}

@Composable
private fun staffBackground() {
    val lineColor = MaterialTheme.colors.onSurface.copy(alpha = 0.2f)
    Canvas(modifier = Modifier.fillMaxSize()) {
        val spacing = 10.dp.toPx()
        val centerY = size.height / 2
        for (i in -2..2) {
            val y = centerY + i * spacing
            drawLine(
                color = lineColor,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.dp.toPx(),
            )
        }
    }
}

@Composable
private fun trebleClef(modifier: Modifier) {
    val color = MaterialTheme.colors.onSurface
    Canvas(modifier = modifier) {
        val centerY = size.height / 2
        val spacing = 10.dp.toPx()
        drawLine(
            color = color,
            start = Offset(size.width * 0.6f, centerY - 3 * spacing),
            end = Offset(size.width * 0.6f, centerY + 3 * spacing),
            strokeWidth = 2.dp.toPx(),
        )
        drawCircle(
            color = color,
            radius = spacing * 0.8f,
            center = Offset(size.width * 0.6f, centerY - 2 * spacing),
            style = Stroke(width = 2.dp.toPx()),
        )
        drawCircle(
            color = color,
            radius = spacing * 1.2f,
            center = Offset(size.width * 0.5f, centerY + spacing),
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}

@Composable
private fun noteOrPauseOnStaff(
    midiNote: Int,
    noteDuration: Int,
    isCurrent: Boolean,
    isPlayed: Boolean,
    modifier: Modifier,
) {
    val color =
        when {
            isCurrent -> MaterialTheme.colors.primary
            isPlayed -> MaterialTheme.colors.onSurface.copy(alpha = 0.3f)
            else -> MaterialTheme.colors.onSurface
        }

    Canvas(modifier = modifier) {
        val spacing = 10.dp.toPx()
        val centerY = size.height / 2

        if (noteDuration > 0) {
            val staffPos = getStaffPosition(midiNote)
            val y = centerY - staffPos * (spacing / 2)

            drawLedgerLines(staffPos, centerY, spacing, color)
            drawNoteSymbol(y, staffPos, noteDuration, spacing, color)
        }
    }
}

private fun DrawScope.drawLedgerLines(
    staffPos: Int,
    centerY: Float,
    spacing: Float,
    color: Color,
) {
    if (staffPos <= -6) {
        for (i in -6 downTo staffPos step 2) {
            val y = centerY - i * (spacing / 2)
            drawLine(
                color.copy(alpha = 0.5f),
                Offset(size.width * 0.2f, y),
                Offset(size.width * 0.8f, y),
                1.dp.toPx(),
            )
        }
    } else if (staffPos >= 6) {
        for (i in 6..staffPos step 2) {
            val y = centerY - i * (spacing / 2)
            drawLine(
                color.copy(alpha = 0.5f),
                Offset(size.width * 0.2f, y),
                Offset(size.width * 0.8f, y),
                1.dp.toPx(),
            )
        }
    }
}

private fun DrawScope.drawNoteSymbol(
    y: Float,
    staffPos: Int,
    duration: Int,
    spacing: Float,
    color: Color,
) {
    val isDotted = duration in listOf(3, 6, 12, 24, 48, 96)
    val baseDuration = if (isDotted) (duration * 2) / 3 else duration

    val isHollow = baseDuration >= 8
    val hasStem = baseDuration < 16
    val flags =
        when {
            baseDuration <= 1 -> 2
            baseDuration <= 2 -> 1
            else -> 0
        }

    if (baseDuration >= 64) {
        drawRect(
            color = color,
            topLeft = Offset(size.width * 0.3f, y - spacing * 0.5f),
            size = Size(spacing * 1.5f, spacing),
            style = Stroke(width = 2.dp.toPx()),
        )
    } else if (baseDuration >= 32) {
        drawRect(
            color = color,
            topLeft = Offset(size.width * 0.3f, y - spacing * 0.4f),
            size = Size(spacing * 1.2f, spacing * 0.8f),
            style = Stroke(width = 2.dp.toPx()),
        )
        drawLine(
            color,
            Offset(size.width * 0.3f - 2f, y - spacing * 0.4f),
            Offset(size.width * 0.3f - 2f, y + spacing * 0.4f),
            1.dp.toPx(),
        )
        drawLine(
            color,
            Offset(size.width * 0.3f + spacing * 1.2f + 2f, y - spacing * 0.4f),
            Offset(size.width * 0.3f + spacing * 1.2f + 2f, y + spacing * 0.4f),
            1.dp.toPx(),
        )
    } else {
        drawOval(
            color = color,
            topLeft = Offset(size.width * 0.3f, y - spacing * 0.4f),
            size = Size(spacing * 1.2f, spacing * 0.8f),
            style = if (isHollow) Stroke(width = 2.dp.toPx()) else Fill,
        )
    }

    if (hasStem) {
        val stemUp = staffPos < 0
        val stemX = if (stemUp) size.width * 0.3f + spacing * 1.2f else size.width * 0.3f
        val stemYEnd = if (stemUp) y - 3f * spacing else y + 3f * spacing

        drawLine(color, Offset(stemX, y), Offset(stemX, stemYEnd), 1.5.dp.toPx())

        for (i in 0 until flags) {
            val flagY = if (stemUp) stemYEnd + i * spacing * 0.5f else stemYEnd - i * spacing * 0.5f
            val flagDirection = if (stemUp) 1f else -1f
            val path =
                Path().apply {
                    moveTo(stemX, flagY)
                    relativeQuadraticTo(
                        spacing * 0.8f,
                        spacing * flagDirection,
                        spacing * 0.8f,
                        spacing * 2f * flagDirection,
                    )
                }
            drawPath(path, color, style = Stroke(width = 1.5.dp.toPx()))
        }
    }

    if (isDotted) {
        val dotX = size.width * 0.3f + spacing * 1.5f
        val dotY = if (staffPos % 2 == 0) y - spacing * 0.25f else y
        drawCircle(
            color = color,
            radius = spacing * 0.12f,
            center = Offset(dotX, dotY),
        )
    }
}

private fun getStaffPosition(midiNote: Int): Int {
    val octave = midiNote / 12
    val noteInOctave = midiNote % 12
    val basePos =
        when (noteInOctave) {
            0 -> -6
            1 -> -6
            2 -> -5
            3 -> -5
            4 -> -4
            5 -> -3
            6 -> -3
            7 -> -2
            8 -> -2
            9 -> -1
            10 -> -1
            11 -> 0
            else -> 0
        }
    return basePos + (octave - 5) * 7
}
