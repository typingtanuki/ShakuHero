package com.shaku.hero.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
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
import com.shaku.hero.data.notation.MeasureCalculator
import com.shaku.hero.data.notation.ShakuhachiNotation
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

/**
 * Single column of notes with vertical scaling proportional to duration.
 * Uses Kinko cards but with dynamic height based on 16th note units.
 * Smoothly scrolls notes to a play line during playback.
 */
@Composable
fun DynamicNoteColumn(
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

  val vScroll = rememberScrollState()
  val density = LocalDensity.current
  val unitH = 30.dp // doubled scale (was 15.dp)
  val playLineY = 80.dp
  val startPauseUnits = 16 // Full note lead-in (4 beats)

  data class CardInfo(
    val type: CardType,
    val note: ShakuhachiNoteWithRegister?,
    val duration: Int,
    val height: Dp,
    val noteIdx: Int,
    val cardKey: Int,
    val renderIdx: Int,
  )

  val cards =
    remember(songNotes) {
      val list = mutableListOf<CardInfo>()
      // Lead-in pause card (key: -1 * 2 + 1 = -1) - no bar line for lead-in
      list.add(CardInfo(CardType.PAUSE, null, startPauseUnits, unitH * startPauseUnits, -1, -1, -1))

      var renderIdx = 0
      songNotes.forEachIndexed { i, n ->
        // Note card (key: i * 2)
        list.add(CardInfo(CardType.NOTE, n, n.noteDuration, unitH * n.noteDuration, i, i * 2, renderIdx))
        renderIdx++
        if (n.pauseDuration > 0) {
          // Pause card (key: i * 2 + 1)
          list.add(
            CardInfo(
              CardType.PAUSE,
              null,
              n.pauseDuration,
              unitH * n.pauseDuration,
              i,
              i * 2 + 1,
              renderIdx,
            ),
          )
          renderIdx++
        }
      }
      list
    }

  // Smooth scrolling logic
  val targetNoteIndex = uiState.playbackNoteIndex
  val targetProgress = uiState.playbackProgress
  val targetInPause = uiState.isPlaybackInPause

  val scrollOffset =
    remember(targetNoteIndex, targetProgress, targetInPause, cards) {
      var offset = 0.dp
      // If we're at the very start (lead-in), scroll offset is 0 so lead-in top is at playLineY
      if (targetNoteIndex == -1 && targetProgress == 0f) return@remember 0.dp

      for (card in cards) {
        if (card.noteIdx == targetNoteIndex) {
          if (card.type == CardType.NOTE && !targetInPause) {
            offset += card.height * targetProgress
            break
          } else if (card.type == CardType.PAUSE && (targetInPause || targetNoteIndex == -1)) {
            offset += card.height * targetProgress
            break
          }
        }
        offset += card.height
      }
      offset
    }

  LaunchedEffect(scrollOffset) {
    vScroll.scrollTo(with(density) { scrollOffset.toPx() }.toInt())
  }

  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
    Box(Modifier.fillMaxSize()) {
      BoxWithConstraints(Modifier.fillMaxSize()) {
        val constraints = this

        Box(Modifier.fillMaxSize()) {
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .verticalScroll(vScroll, enabled = !uiState.isPlaying && !uiState.isListening),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            // Lead-in top will start at exactly playLineY
            Spacer(modifier = Modifier.height(playLineY))

            cards.forEach { card ->
              val ni = card.noteIdx
              val prev16 =
                if (ni >= 0) songNotes.take(ni).sumOf { it.noteDuration + it.pauseDuration } else 0

              val markup =
                if (card.type == CardType.PAUSE) {
                  val prevPlusNote = if (ni >= 0) prev16 + songNotes[ni].noteDuration else 0
                  notation.getPauseDurationMarkup(card.duration, prevPlusNote)
                } else {
                  notation.getNoteDurationMarkup(
                    card.duration,
                    prev16,
                    (ni >= 0 && songNotes[ni].tremolo > 0f),
                  )
                }

              NoteColumnCard(
                type = card.type,
                note = card.note,
                duration = card.duration,
                showRegister = card.type == CardType.NOTE && ni >= 0 && showReg[ni],
                isCurrent = (ni == currentNoteIndex),
                isPlayed = (ni >= 0 && ni < currentNoteIndex),
                playbackProgress = 0f,
                playAlongProgress = 0f,
                isRepeat = card.type == CardType.NOTE && ni >= 0 && isRep[ni],
                markup = markup,
                notation = notation,
                onClick = { if (ni >= 0) onNoteClick(ni) },
                showPillBackground = true,
                matchProgress = uiState.noteCorrectDurationProgress[card.cardKey] ?: 0f,
                modifier =
                  Modifier
                    .width(60.dp)
                    .height(card.height),
              )
            }

            Spacer(modifier = Modifier.height(constraints.maxHeight - playLineY))
          }

          // Play Line
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(top = playLineY)
                .height(2.dp)
                .background(MaterialTheme.colors.secondary.copy(alpha = 0.6f)),
          )

          CommonVerticalScrollbar(
            scrollState = vScroll,
            modifier = Modifier.align(Alignment.CenterStart).fillMaxHeight(),
          )
        }
      }
    }
  }
}

@Composable
private fun DynamicHorizontalMeasureLine(modifier: Modifier = Modifier) {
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
