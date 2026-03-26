package com.shaku.hero.ui.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.shaku.hero.data.TimeSignature
import com.shaku.hero.data.notation.CardSize
import com.shaku.hero.data.notation.MeasureCalculator
import com.shaku.hero.data.notation.ShakuhachiNotation
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

/**
 * Horizontal list of notes that displays current and next notes larger.
 * Uses Right-to-Left layout for traditional Kinko/Chikuho notation.
 * Redistributes notes into columns based on available height.
 */
@Composable
fun NoteColumnsRightToLeft(
  uiState: SongPlaybackUiState,
  onNoteClick: (Int) -> Unit,
  showTimeSignatures: Boolean = true,
) {
  val songNotes = uiState.songNotes

  val currentNoteIndex = uiState.currentNoteIndex
  val notation = ShakuhachiNotation(uiState.notation)
  val timeSignature = uiState.selectedSong?.timeSignature ?: TimeSignature.COMMON_TIME
  val renderInfo =
    remember(songNotes, timeSignature) {
      MeasureCalculator.getRenderInfo(songNotes, timeSignature)
    }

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
        val baseH = 60.dp
        val pad = 8.dp
        val availableH = maxHeight - pad

        data class CardInfo(
          val type: CardType,
          val note: ShakuhachiNoteWithRegister?,
          val duration: Int,
          val height: Dp,
          val noteIdx: Int,
          val subIdx: Int,
          val units: Int,
          val renderIdx: Int,
        )

        val flatCards = mutableListOf<CardInfo>()
        var renderIdx = 0
        songNotes.forEachIndexed { i, n ->
          if (!notation.useDurationCard()) {
            val infoIdx = renderIdx
            renderIdx++
            flatCards.add(
              CardInfo(
                CardType.NOTE,
                n,
                n.noteDuration,
                baseH,
                i,
                0,
                n.noteDuration,
                infoIdx,
              ),
            )
            if (n.pauseDuration > 0) {
              val pauseInfoIdx = renderIdx
              renderIdx++
              val h = getPauseHeight(n.pauseDuration, notation.cardSize(), baseH)
              flatCards.add(
                CardInfo(
                  CardType.PAUSE,
                  null,
                  n.pauseDuration,
                  h,
                  i,
                  -1,
                  n.pauseDuration,
                  pauseInfoIdx,
                ),
              )
            }
          } else {
            val noteCards = (n.noteDuration / 4).coerceAtLeast(1)
            for (cardIdx in 0 until noteCards) {
              val type = if (cardIdx == 0) CardType.NOTE else CardType.DURATION
              val h = getNoteHeight(n.noteDuration, baseH)
              val infoIdx = renderIdx
              renderIdx++
              flatCards.add(
                CardInfo(
                  type,
                  if (cardIdx == 0) n else null,
                  n.noteDuration,
                  h,
                  i,
                  cardIdx,
                  if (n.noteDuration < 4) n.noteDuration else 4,
                  infoIdx,
                ),
              )
            }
            if (n.pauseDuration > 0) {
              val pauseInfoIdx = renderIdx
              renderIdx++
              val h = getPauseHeight(n.pauseDuration, notation.cardSize(), baseH)
              flatCards.add(
                CardInfo(
                  CardType.PAUSE,
                  null,
                  n.pauseDuration,
                  h,
                  i,
                  -1,
                  n.pauseDuration,
                  pauseInfoIdx,
                ),
              )
            }
          }
        }

        val cols = mutableListOf<List<CardInfo>>()
        var curCol = mutableListOf<CardInfo>()
        var curH = 0.dp
        var forceNewColumn = false
        flatCards.forEach { card ->
          if ((curH + card.height > availableH || forceNewColumn) && curCol.isNotEmpty()) {
            cols.add(curCol)
            curCol = mutableListOf()
            curH = 0.dp
          }
          curCol.add(card)
          curH += card.height
          forceNewColumn = card.type == CardType.PAUSE && card.duration >= 8
        }
        if (curCol.isNotEmpty()) cols.add(curCol)

        LaunchedEffect(currentNoteIndex) {
          if (currentNoteIndex >= 0) {
            val colIdx = cols.indexOfFirst { col -> col.any { it.noteIdx == currentNoteIndex } }
            if (colIdx >= 0) {
              val colWidthPx = with(density) { (40.dp + 8.dp).toPx() }
              val startOffset = colIdx * colWidthPx
              val viewportWidth = with(density) { constraints.maxWidth.toPx() }
              val currentHScroll = hScroll.value.toFloat()

              if (startOffset < currentHScroll || startOffset + colWidthPx > currentHScroll + viewportWidth) {
                hScroll.animateScrollTo(startOffset.toInt())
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
              cols.forEach { cc ->
                Column {
                  cc.forEach { card ->
                    val ni = card.noteIdx
                    val prev16 =
                      if (ni >= 0) {
                        songNotes
                          .take(ni)
                          .sumOf { it.noteDuration + it.pauseDuration }
                      } else {
                        0
                      }
                    val subIdx = card.subIdx

                    val markup =
                      if (card.type == CardType.PAUSE) {
                        notation.getPauseDurationMarkup(
                          card.duration,
                          if (ni >= 0) prev16 + songNotes[ni].noteDuration else 0,
                        )
                      } else {
                        notation.getNoteDurationMarkup(
                          card.duration,
                          prev16,
                          if (ni >= 0) songNotes[ni].tremolo > 0f else false,
                        )
                      }

                    fun getCardProg(
                      total: Float,
                      sIdx: Int,
                    ): Float {
                      if (sIdx == -1) return total
                      val noteCards = (songNotes[ni].noteDuration / 4).coerceAtLeast(1)
                      if (noteCards <= 1) return total
                      val start = sIdx.toFloat() / noteCards
                      return ((total - start) * noteCards).coerceIn(0f, 1f)
                    }

                    val pbProg =
                      if (uiState.playbackNoteIndex == ni) {
                        if (card.type == CardType.NOTE || card.type == CardType.DURATION) {
                          if (!uiState.isPlaybackInPause) {
                            getCardProg(uiState.playbackProgress, subIdx)
                          } else {
                            1f
                          }
                        } else if (card.type == CardType.PAUSE) {
                          if (uiState.isPlaybackInPause) uiState.playbackProgress else 0f
                        } else {
                          0f
                        }
                      } else if (uiState.playbackNoteIndex > ni) {
                        1f
                      } else {
                        0f
                      }

                    val paProg =
                      if (uiState.playAlongNoteIndex == ni) {
                        if (card.type == CardType.NOTE || card.type == CardType.DURATION) {
                          if (!uiState.isPlayAlongInPause) {
                            getCardProg(uiState.playAlongProgress, subIdx)
                          } else {
                            1f
                          }
                        } else if (card.type == CardType.PAUSE) {
                          if (uiState.isPlayAlongInPause) uiState.playAlongProgress else 0f
                        } else {
                          0f
                        }
                      } else if (uiState.playAlongNoteIndex > ni) {
                        1f
                      } else {
                        0f
                      }

                    NoteColumnCard(
                      type = card.type,
                      note = card.note,
                      duration = card.duration,
                      showRegister = ni >= 0 && showReg[ni],
                      isCurrent = (ni == currentNoteIndex),
                      isPlayed = (ni < currentNoteIndex),
                      playbackProgress = pbProg,
                      playAlongProgress = paProg,
                      isRepeat = notation.useRepeatGlyph() && ni >= 0 && isRep[ni],
                      markup = markup,
                      notation = notation,
                      onClick = { if (ni >= 0) onNoteClick(ni) },
                      length = uiState.selectedLength,
                      modifier =
                        Modifier
                          .width(40.dp)
                          .height(card.height),
                    )
                  }
                }
              }
            }
          }

          CommonVerticalScrollbar(
            scrollState = vScroll,
            modifier = Modifier.align(Alignment.CenterStart).fillMaxHeight(),
          )
          CommonHorizontalScrollbar(
            scrollState = hScroll,
            modifier =
              Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
          )
        }
      }
    }
  }
}

private fun getNoteHeight(
  noteDuration: Int,
  baseH: androidx.compose.ui.unit.Dp,
): androidx.compose.ui.unit.Dp =
  when (noteDuration) {
    1 -> 30.dp
    2 -> 30.dp
    else -> baseH
  }

private fun getPauseHeight(
  pauseDuration: Int,
  cardSize: CardSize,
  baseH: androidx.compose.ui.unit.Dp,
): androidx.compose.ui.unit.Dp =
  when (cardSize) {
    CardSize.FIXED -> baseH
    CardSize.SEMI_PROPORTIONAL -> {
      when (pauseDuration) {
        1 -> 30.dp
        2 -> 30.dp
        else ->
          if (pauseDuration >= 8) {
            baseH
          } else {
            baseH * (pauseDuration / 4).coerceAtLeast(1)
          }
      }
    }

    CardSize.PROPORTIONAL -> {
      if (pauseDuration >= 8) {
        baseH
      } else {
        baseH * (pauseDuration / 4).coerceAtLeast(1)
      }
    }
  }

@Composable
private fun HorizontalMeasureLine(modifier: Modifier = Modifier) {
  val lineColor = MaterialTheme.colors.onSurface.copy(alpha = 0.5f)
  Canvas(modifier = modifier.height(2.dp)) {
    drawLine(
      color = lineColor,
      start = Offset(0f, size.height / 2),
      end = Offset(size.width, size.height / 2),
      strokeWidth = 1.5.dp.toPx(),
    )
  }
}
