package com.shaku.hero.ui.components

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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.shaku.hero.data.ShakuhachiNote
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
  onNoteClick: ((Int) -> Unit)? = null,
  onNoteLongClick: ((Int) -> Unit)? = null,
  verticalScrollingEnabled: Boolean = true,
) {
  NotationScale(uiState.notation) {
    DynamicNoteColumnContent(uiState, onNoteClick, onNoteLongClick, verticalScrollingEnabled)
  }
}

@Composable
private fun DynamicNoteColumnContent(
  uiState: SongPlaybackUiState,
  onNoteClick: ((Int) -> Unit)?,
  onNoteLongClick: ((Int) -> Unit)?,
  verticalScrollingEnabled: Boolean,
) {
  val songNotes = uiState.songNotes
  val currentNoteIndex = uiState.currentNoteIndex
  val notation = ShakuhachiNotation(uiState.notation)

  val showReg =
    remember(songNotes) {
      songNotes.mapIndexed { i, n -> i == 0 || n.register != songNotes[i - 1].register }
    }
  val isRep =
    remember(songNotes) {
      songNotes.mapIndexed { i, n ->
        i > 0 &&
          n.note != ShakuhachiNote.REST &&
          n.note != ShakuhachiNote.PHRASE_END &&
          n.note == songNotes[i - 1].note &&
          n.register == songNotes[i - 1].register
      }
    }

  val vScroll = rememberScrollState()
  val density = LocalDensity.current
  val unitH = 30.dp // doubled scale (was 15.dp)
  val playLineY = 80.dp
  val startPauseUnits = uiState.leadInUnits
  val kinkoTimingSong = uiState.selectedSong?.takeIf { it.kinkoScoreTiming != null }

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
    remember(songNotes, startPauseUnits, kinkoTimingSong) {
      val list = mutableListOf<CardInfo>()
      // Lead-in pause card (key: -1) - no bar line for lead-in
      list.add(CardInfo(CardType.PAUSE, null, startPauseUnits, unitH * startPauseUnits, -1, -1, -1))

      var renderIdx = 0
      var timingCursor = 0
      songNotes.forEachIndexed { i, n ->
        val noteStart = kinkoTimingSong?.noteStartInSixteenths(i)?.toInt() ?: timingCursor
        val noteDuration = kinkoTimingSong?.noteDurationInSixteenths(i)?.toInt() ?: n.noteDuration
        val gap = noteStart - timingCursor
        if (kinkoTimingSong != null && gap > 0) {
          list.add(CardInfo(CardType.GAP, null, gap, unitH * gap, -2, -2, -2))
        }
        val isRest = n.note == ShakuhachiNote.REST
        val isPhraseEnd = n.note == ShakuhachiNote.PHRASE_END

        if (isPhraseEnd) {
          list.add(
            CardInfo(
              CardType.PHRASE_END,
              n,
              noteDuration,
              if (noteDuration >
                0
              ) {
                unitH * noteDuration
              } else {
                8.dp
              },
              i,
              i,
              renderIdx++,
            ),
          )
        } else {
          val type = if (isRest) CardType.PAUSE else CardType.NOTE
          list.add(CardInfo(type, n, noteDuration, unitH * noteDuration, i, i, renderIdx))
          renderIdx++
        }
        timingCursor = noteStart + noteDuration
      }
      list
    }

  // Smooth scrolling logic
  val targetNoteIndex = uiState.playbackNoteIndex
  val targetProgress = uiState.playbackProgress

  val scrollOffset =
    remember(targetNoteIndex, targetProgress, cards) {
      var offset = 0.dp
      // If we're at the very start (lead-in), and progress is 0, scroll offset is 0
      if (targetNoteIndex == -1 && targetProgress == 0f) return@remember 0.dp

      for (card in cards) {
        if (card.noteIdx == targetNoteIndex) {
          offset += card.height * targetProgress
          break
        }
        offset += card.height
      }
      offset
    }

  if (verticalScrollingEnabled) {
    LaunchedEffect(scrollOffset) {
      vScroll.scrollTo(with(density) { scrollOffset.toPx() }.toInt())
    }
  }

  val containerModifier =
    if (verticalScrollingEnabled) {
      Modifier.fillMaxSize()
    } else {
      Modifier.fillMaxWidth()
    }

  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
    Box(containerModifier) {
      BoxWithConstraints(containerModifier) {
        val constraints = this

        Box(containerModifier) {
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .then(
                  if (verticalScrollingEnabled) {
                    Modifier.verticalScroll(vScroll, enabled = !uiState.isPlaying && !uiState.isListening)
                  } else {
                    Modifier
                  },
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            // Lead-in top will start at exactly playLineY
            Spacer(modifier = Modifier.height(playLineY))

            cards.forEach { card ->
              val ni = card.noteIdx
              val prev16 =
                if (ni >= 0) {
                  kinkoTimingSong?.noteStartInSixteenths(ni)?.toInt() ?: songNotes.take(ni).sumOf { it.noteDuration }
                } else {
                  0
                }

              val baseMarkup =
                if (ni >= 0) {
                  notation.getNoteDurationMarkup(
                    songNotes[ni].note,
                    card.duration,
                    prev16,
                    songNotes[ni].tremoloAmplitude > 0f,
                  )
                } else {
                  // Lead-in pause
                  com.shaku.hero.data.notation
                    .DurationMarkup(showPauseCircle = true)
                }
              val markup =
                if (kinkoTimingSong != null && ni >= 0) {
                  baseMarkup.copy(
                    kinkoBeatPoints = kinkoTimingSong.kinkoBeatPointsForNote(ni),
                    hasKinkoSourceTiming = true,
                  )
                } else {
                  baseMarkup
                }

              NoteColumnCard(
                type = card.type,
                note = card.note,
                duration = card.duration,
                showRegister = card.type == CardType.NOTE && ni >= 0 && showReg[ni],
                isCurrent = (ni == currentNoteIndex),
                isPlayed = (ni in 0..<currentNoteIndex),
                playbackProgress = 0f,
                playAlongProgress = 0f,
                isRepeat = card.type == CardType.NOTE && ni >= 0 && isRep[ni],
                markup = markup,
                notation = notation,
                onClick =
                  if (ni >= 0) {
                    onNoteClick?.let { callback -> { callback(ni) } }
                  } else {
                    null
                  },
                onLongClick = if (ni >= 0) onNoteLongClick?.let { callback -> { callback(ni) } } else null,
                isLoopEndpoint =
                  uiState.loopStartIndex != null &&
                    uiState.loopEndIndex != null &&
                    (ni == uiState.loopStartIndex || ni == uiState.loopEndIndex),
                showPillBackground = true,
                matchProgress = uiState.noteCorrectDurationProgress[card.cardKey] ?: 0f,
                length = uiState.selectedLength,
                showSilentBeatMarkers = uiState.showSilentBeatMarkers,
                modifier =
                  Modifier
                    .width(60.dp)
                    .height(card.height),
              )
            }

            if (verticalScrollingEnabled) {
              Spacer(modifier = Modifier.height(constraints.maxHeight - playLineY))
            }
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

          if (verticalScrollingEnabled) {
            CommonVerticalScrollbar(
              scrollState = vScroll,
              modifier = Modifier.align(Alignment.CenterStart).fillMaxHeight(),
            )
          }
        }
      }
    }
  }
}
