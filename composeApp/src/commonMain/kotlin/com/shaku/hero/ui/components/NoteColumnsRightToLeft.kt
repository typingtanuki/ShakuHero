package com.shaku.hero.ui.components

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.floor

/**
 * Horizontal list of notes that displays current and next notes larger.
 * Uses Right-to-Left layout for traditional Kinko notation.
 * Redistributes notes into columns based on available height.
 */
@Composable
fun NoteColumnsRightToLeft(
    songNotes: List<ShakuhachiNoteWithRegister>,
    currentNoteIndex: Int,
) {
    val showReg =
        remember(songNotes) {
            songNotes.mapIndexed { i, n -> i == 0 || n.register != songNotes[i - 1].register }
        }
    val isRep =
        remember(songNotes) {
            songNotes.mapIndexed { i, n -> i > 0 && n.note == songNotes[i - 1].note && n.register == songNotes[i - 1].register }
        }

    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()
    val density = LocalDensity.current

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val constraints = this
                val cH = 60.dp
                val sH = 8.dp
                val pad = 16.dp // Vertical padding total
                val availableH = maxHeight - pad

                // Calculate how many cards fit vertically
                val nR = floor((availableH + sH).value / (cH + sH).value).toInt().coerceAtLeast(1)

                // Flatten all cards (Note, Duration extension, Pause)
                val cards = mutableListOf<Triple<CardType, ShakuhachiNoteWithRegister?, Int>>()
                val cToN = mutableListOf<Int>()
                songNotes.forEachIndexed { i, n ->
                    cards.add(Triple(CardType.NOTE, n, n.noteDuration))
                    cToN.add(i)
                    if (n.noteDuration > 4) {
                        cards.add(Triple(CardType.DURATION, null, n.noteDuration))
                        cToN.add(i)
                    }
                    if (n.pauseDuration > 0) {
                        cards.add(Triple(CardType.PAUSE, null, n.pauseDuration))
                        cToN.add(i)
                    }
                }

                val cols = cards.chunked(nR)

                // Auto-scroll logic: ensures current note and next 2 notes are visible
                LaunchedEffect(currentNoteIndex, nR) {
                    if (currentNoteIndex >= 0 && nR > 0) {
                        val cardIdxStart = cToN.indexOf(currentNoteIndex)
                        val targetIndexEnd = (currentNoteIndex + 2).coerceAtMost(songNotes.size - 1)
                        val cardIdxEnd = cToN.lastIndexOf(targetIndexEnd)

                        if (cardIdxStart >= 0 && cardIdxEnd >= 0) {
                            val colIdxStart = cardIdxStart / nR
                            val colIdxEnd = cardIdxEnd / nR

                            val colWidthPx = with(density) { (40.dp + 8.dp).toPx() }
                            val startOffset = colIdxStart * colWidthPx
                            val endOffset = (colIdxEnd + 1) * colWidthPx

                            val viewportWidth = with(density) { constraints.maxWidth.toPx() }
                            val currentHScroll = hScroll.value.toFloat()

                            if (startOffset < currentHScroll) {
                                // Current note is cut off on the right
                                hScroll.animateScrollTo(startOffset.toInt())
                            } else if (endOffset > currentHScroll + viewportWidth) {
                                // Next notes are below viewport
                                hScroll.animateScrollTo((endOffset - viewportWidth).toInt())
                            }
                        }
                    }
                }

                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .horizontalScroll(hScroll)
                            .verticalScroll(vScroll),
                    ) {
                        Row(
                            Modifier.padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            cols.forEachIndexed { ci, cc ->
                                Column(verticalArrangement = Arrangement.spacedBy(sH)) {
                                    cc.forEachIndexed { ri, (t, n, d) ->
                                        val globalIdx = ci * nR + ri
                                        val ni = cToN.getOrNull(globalIdx) ?: -1
                                        if (ni >= 0) {
                                            var dot: String? = null
                                            var dotsCount: Int? = null
                                            
                                            // Cumulative 16th count to determine L/R dot position
                                            val prev16 = songNotes.take(ni).sumOf { it.noteDuration + it.pauseDuration }
                                            
                                            if (t == CardType.NOTE) {
                                                dot = if (((prev16 + d) / 4) % 2 == 1) "right" else "left"
                                                if (d >= 4) dotsCount = d / 4
                                            } else if (t == CardType.PAUSE) {
                                                dot = if (((prev16 + songNotes[ni].noteDuration + d) / 4) % 2 == 1) "right" else "left"
                                                if (d >= 4) dotsCount = d / 4
                                            }

                                            NoteColumnCard(
                                                type = t,
                                                note = n,
                                                duration = d,
                                                showRegister = showReg[ni],
                                                isCurrent = (ni == currentNoteIndex),
                                                isPlayed = (ni < currentNoteIndex),
                                                isRepeat = isRep[ni],
                                                dotPosition = dot,
                                                dotCount = dotsCount,
                                                modifier = Modifier.width(40.dp).height(cH),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    commonVerticalScrollbar(
                        scrollState = vScroll,
                        modifier = Modifier.align(Alignment.CenterStart).fillMaxHeight(),
                    )
                    commonHorizontalScrollbar(
                        scrollState = hScroll,
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 8.dp),
                    )
                }
            }
        }
    }
}
