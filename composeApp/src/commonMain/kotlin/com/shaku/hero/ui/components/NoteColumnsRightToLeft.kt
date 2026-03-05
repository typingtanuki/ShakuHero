package com.shaku.hero.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.floor

/**
 * Horizontal list of notes that displays current and next notes larger
 */
@Composable
fun noteColumnsRightToLeft(
    songNotes: List<ShakuhachiNoteWithRegister>,
    currentNoteIndex: Int,
) {
    // Compute flags for register and repeat logic
    val showRegisterFlags = mutableListOf<Boolean>()
    var lastRegister: String? = null
    val isRepeatFlags = mutableListOf<Boolean>()
    var lastNote: ShakuhachiNoteWithRegister? = null

    songNotes.forEachIndexed { idx, note ->
        val show = (idx == 0) || (note.register.label != lastRegister)
        showRegisterFlags.add(show)
        lastRegister = note.register.label

        val isRepeat =
            idx > 0 &&
                note.note == lastNote?.note &&
                note.register == lastNote?.register
        isRepeatFlags.add(isRepeat)
        lastNote = note
    }

    val scrollState = rememberScrollState()

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
    ) {
        val columnHeightPx = maxHeight.value
        val cardsPerColumn = floor(columnHeightPx / 80f).toInt().coerceAtLeast(1)

        // Build all cards as data, and track note indices for NOTE cards
        val allCardsData = mutableListOf<Triple<CardType, ShakuhachiNoteWithRegister?, Double?>>()
        val noteIndices = mutableListOf<Int>()
        songNotes.forEachIndexed { idx, note ->
            allCardsData.add(Triple(CardType.NOTE, note, note.noteDuration.toDouble()))
            noteIndices.add(idx)
            if (note.noteDuration > 4.0) {
                allCardsData.add(Triple(CardType.DURATION, null, note.noteDuration.toDouble()))
                noteIndices.add(idx)
            }
            if (note.pauseDuration > 2.0) {
                allCardsData.add(Triple(CardType.PAUSE, null, note.pauseDuration.toDouble()))
                noteIndices.add(idx)
            }
        }

        // Chunk both lists so the first chunk is the rightmost column
        val columns = allCardsData.chunked(cardsPerColumn).reversed()

        Row(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.Start),
            verticalAlignment = Alignment.Top,
        ) {
            columns.forEachIndexed { colIdx, columnCards ->
                Column(
                    verticalArrangement = Arrangement.Top,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxHeight(),
                ) {
                    val reversedColIdx = columns.size - 1 - colIdx
                    columnCards.forEachIndexed { rowIdx, cardData ->
                        val (type, note, duration) = cardData
                        val globalIdx = reversedColIdx * cardsPerColumn + rowIdx
                        val noteIdx = noteIndices.getOrNull(globalIdx) ?: -1
                        val showRegister = if (noteIdx >= 0) showRegisterFlags.getOrNull(noteIdx) == true else false
                        val isRepeat = if (noteIdx >= 0) isRepeatFlags.getOrNull(noteIdx) == true else false
                        val isCurrent = (noteIdx == currentNoteIndex)
                        val isPlayed = (noteIdx < currentNoteIndex)

                        // Dot position logic (only for NOTE)
                        var dotPosition: String? = null
                        var dotCount: Int? = null
                        if (type == CardType.NOTE && note != null && noteIdx >= 0) {
                            var beatsSinceStart = 0.0
                            for (i in 0 until noteIdx) {
                                beatsSinceStart += songNotes[i].noteDuration.toDouble() + songNotes[i].pauseDuration.toDouble()
                            }
                            dotPosition = when {
                                (beatsSinceStart % 8 == 0.0) -> "right"
                                (beatsSinceStart % 4 == 0.0) -> "left"
                                else -> null
                            }
                            // For long notes, display dots based on duration
                            dotCount = kotlin.math.ceil(note.noteDuration.toDouble() / 8).toInt()
                        }

                        NoteColumnCard(
                            type = type,
                            note = note,
                            duration = (duration ?: 0.0).toInt(),
                            showRegister = showRegister,
                            isCurrent = isCurrent,
                            isPlayed = isPlayed,
                            isRepeat = isRepeat,
                            dotPosition = dotPosition,
                            dotCount = dotCount,
                            modifier = Modifier.width(56.dp).height(80.dp),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        }
        // Scroll to right-most on first composition
        LaunchedEffect(Unit) {
            scrollState.scrollTo(scrollState.maxValue)
        }
    }
}
