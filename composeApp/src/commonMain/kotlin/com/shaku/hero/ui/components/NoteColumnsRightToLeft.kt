package com.shaku.hero.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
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
fun noteColumnsRightToLeft(
    songNotes: List<ShakuhachiNoteWithRegister>,
    currentNoteIndex: Int,
) {
    val showReg =
        remember(songNotes) {
            songNotes.mapIndexed { i, n -> i == 0 || n.register != songNotes[i - 1].register }
        }
    val isRep =
        remember(songNotes) {
            songNotes.mapIndexed { i, n ->
                i > 0 &&
                    n.note == songNotes[i - 1].note &&
                    n.register == songNotes[i - 1].register &&
                    songNotes[i - 1].pauseDuration == 0
            }
        }

    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()
    val density = LocalDensity.current

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val constraints = this
                val cH = 60.dp
                val sH = 2.dp // Reduced vertical space
                val pad = 8.dp // Reduced vertical padding
                val availableH = maxHeight - pad

                // Calculate how many cards fit vertically
                val nR = floor((availableH + sH).value / (cH + sH).value).toInt().coerceAtLeast(1)

                // Flatten all cards (Note, Duration extension, Pause)
                val cards = mutableListOf<Triple<CardType, ShakuhachiNoteWithRegister?, Int>>()
                val cToN = mutableListOf<Int>()
                songNotes.forEachIndexed { i, n ->
                    cards.add(Triple(CardType.NOTE, n, n.noteDuration))
                    cToN.add(i)
                    // Only show long note card when note is >= 12 16th notes
                    if (n.noteDuration >= 12) {
                        cards.add(Triple(CardType.DURATION, null, n.noteDuration))
                        cToN.add(i)
                    }
                    if (n.pauseDuration > 0) {
                        cards.add(Triple(CardType.PAUSE, null, n.pauseDuration))
                        cToN.add(i)
                    }
                }

                val cols = cards.chunked(nR)

                // Auto-scroll logic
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
                                hScroll.animateScrollTo(startOffset.toInt())
                            } else if (endOffset > currentHScroll + viewportWidth) {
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

                                            val prev16 = songNotes.take(ni).sumOf { it.noteDuration + it.pauseDuration }

                                            if (t == CardType.NOTE) {
                                                dot = if (((prev16 + d) / 4) % 2 == 1) "right" else "left"
                                                if (d >= 4) dotsCount = d / 4
                                            } else if (t == CardType.PAUSE) {
                                                dot = if (((prev16 + songNotes[ni].noteDuration + d) / 4) % 2 == 1) "right" else "left"
                                                if (d >= 4) dotsCount = d / 4
                                            }

                                            noteColumnCard(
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
