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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.notation.CardSize
import com.shaku.hero.data.notation.DurationMarkup
import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.notation.ShakuhachiNotation
import com.shaku.hero.data.notation.chikuhoDurationScale
import com.shaku.hero.data.notation.isMyoan
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

/**
 * Horizontal list of notes that displays current and next notes larger.
 * Uses Right-to-Left layout for traditional Kinko/Chikuho notation.
 * Redistributes notes into columns based on available height.
 */
@Composable
fun NoteColumnsRightToLeft(
  uiState: SongPlaybackUiState,
  onNoteClick: ((Int) -> Unit)? = null,
  onNoteLongClick: ((Int) -> Unit)? = null,
  verticalScrollingEnabled: Boolean = true,
) {
  NotationScale(uiState.notation) {
    NoteColumnsRightToLeftContent(uiState, onNoteClick, onNoteLongClick, verticalScrollingEnabled)
  }
}

@Composable
private fun NoteColumnsRightToLeftContent(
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

  val hScroll = rememberScrollState()
  val vScroll = rememberScrollState()
  val density = LocalDensity.current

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
        val noteStartUnits = IntArray(songNotes.size)
        val kinkoTimingSong = uiState.selectedSong?.takeIf { it.kinkoScoreTiming != null }
        var totalSongUnits = 0
        songNotes.forEachIndexed { index, songNote ->
          val start =
            kinkoTimingSong?.noteStartInSixteenths(index)?.toInt() ?: totalSongUnits
          val duration =
            kinkoTimingSong?.noteDurationInSixteenths(index)?.toInt() ?: songNote.noteDuration
          noteStartUnits[index] = start
          totalSongUnits = maxOf(totalSongUnits, start + duration)
        }
        val measureUnits = uiState.selectedSong?.timeSignature?.sixteenthNotesPerMeasure ?: 16
        val isTozan = notation.noteGlyphSet() == NoteGlyphSet.TOZAN_KANA
        val isChikuho = notation.noteGlyphSet() == NoteGlyphSet.FUHOU_KANA
        val isMyoan = notation.noteGlyphSet().isMyoan()
        var renderIdx = 0
        var timingCursor = 0
        songNotes.forEachIndexed { i, n ->
          val noteDuration =
            kinkoTimingSong?.noteDurationInSixteenths(i)?.toInt() ?: n.noteDuration
          val isRest = n.note == ShakuhachiNote.REST
          val isPhraseEnd = n.note == ShakuhachiNote.PHRASE_END
          val gap = noteStartUnits[i] - timingCursor
          if (kinkoTimingSong != null && gap > 0) {
            flatCards.add(CardInfo(CardType.GAP, null, gap, baseH * (gap / 4f), -2, 0, gap, renderIdx++))
          }

          if (isPhraseEnd) {
            flatCards.add(
              CardInfo(
                CardType.PHRASE_END,
                n,
                noteDuration,
                if (isMyoan) 18.dp else 8.dp,
                i,
                0,
                0,
                renderIdx++,
              ),
            )
          } else if (!notation.useDurationCard() || isRest) {
            val infoIdx = renderIdx
            renderIdx++
            val type = if (isRest) CardType.PAUSE else CardType.NOTE
            val h =
              when {
                isChikuho -> getChikuhoNoteHeight(noteDuration, baseH)
                isMyoan && isRest -> 24.dp
                isMyoan -> getMyoanNoteHeight(noteDuration, baseH)
                isRest -> getPauseHeight(noteDuration, notation.cardSize(), baseH)
                else -> baseH
              }
            flatCards.add(
              CardInfo(
                type,
                n,
                noteDuration,
                h,
                i,
                0,
                noteDuration,
                infoIdx,
              ),
            )
          } else {
            val noteCards =
              (if (isTozan) (noteDuration + 3) / 4 else noteDuration / 4).coerceAtLeast(1)
            for (cardIdx in 0 until noteCards) {
              val type = if (cardIdx == 0) CardType.NOTE else CardType.DURATION
              val units =
                if (isTozan) {
                  (noteDuration - cardIdx * 4).coerceIn(1, 4)
                } else if (noteDuration < 4) {
                  noteDuration
                } else {
                  4
                }
              val h = getNoteHeight(if (isTozan) units else noteDuration, baseH)
              val infoIdx = renderIdx
              renderIdx++
              flatCards.add(
                CardInfo(
                  type,
                  if (cardIdx == 0) n else null,
                  noteDuration,
                  h,
                  i,
                  cardIdx,
                  units,
                  infoIdx,
                ),
              )
            }
          }
          timingCursor = noteStartUnits[i] + noteDuration
        }

        // Group into phrases
        val phrases = mutableListOf<List<CardInfo>>()
        var currentPhrase = mutableListOf<CardInfo>()
        flatCards.forEach { card ->
          currentPhrase.add(card)
          if (card.type == CardType.PHRASE_END) {
            phrases.add(currentPhrase)
            currentPhrase = mutableListOf()
          }
        }
        if (currentPhrase.isNotEmpty()) phrases.add(currentPhrase)

        val cols = mutableListOf<List<CardInfo>>()
        var curCol = mutableListOf<CardInfo>()
        var curH = 0.dp

        phrases.forEach { phrase ->
          val phraseHeight = phrase.fold(0.dp) { acc, card -> acc + card.height }

          if (curH + phraseHeight <= availableH) {
            // Phrase fits entirely
            curCol.addAll(phrase)
            curH += phraseHeight
          } else {
            // Phrase doesn't fit in remaining space
            if (curCol.isNotEmpty()) {
              cols.add(curCol)
              curCol = mutableListOf()
              curH = 0.dp
            }

            // If phrase still doesn't fit in a fresh column, split it (word wrap)
            var remainingPhrase = phrase
            while (remainingPhrase.isNotEmpty()) {
              val phraseHeightRemaining = remainingPhrase.fold(0.dp) { acc, card -> acc + card.height }
              if (phraseHeightRemaining <= availableH) {
                curCol.addAll(remainingPhrase)
                curH += phraseHeightRemaining
                remainingPhrase = emptyList()
              } else {
                // Split phrase: take as many as fit
                var splitIdx = 0
                var splitH = 0.dp
                while (splitIdx < remainingPhrase.size && splitH + remainingPhrase[splitIdx].height <= availableH) {
                  splitH += remainingPhrase[splitIdx].height
                  splitIdx++
                }

                if (splitIdx == 0) {
                  // Single card is too big for the whole column (shouldn't happen with standard baseH, but for safety)
                  curCol.add(remainingPhrase[0])
                  cols.add(curCol)
                  curCol = mutableListOf()
                  curH = 0.dp
                  remainingPhrase = remainingPhrase.drop(1)
                } else {
                  curCol.addAll(remainingPhrase.take(splitIdx))
                  cols.add(curCol)
                  curCol = mutableListOf()
                  curH = 0.dp
                  remainingPhrase = remainingPhrase.drop(splitIdx)
                }
              }
            }
          }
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

        Box(containerModifier) {
          Box(
            Modifier
              .fillMaxSize()
              .then(
                if (verticalScrollingEnabled) {
                  Modifier.horizontalScroll(hScroll).verticalScroll(vScroll)
                } else {
                  Modifier
                },
              ),
          ) {
            Row(
              Modifier.padding(8.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              cols.forEach { cc ->
                Column {
                  cc.forEach { card ->
                    val ni = card.noteIdx
                    val prev16 = if (ni >= 0) noteStartUnits[ni] else 0
                    val subIdx = card.subIdx

                    val baseMarkup =
                      if (ni >= 0 && !(notation.noteGlyphSet() == NoteGlyphSet.TOZAN_KANA && card.type == CardType.DURATION)) {
                        notation.getNoteDurationMarkup(
                          songNotes[ni].note,
                          card.duration,
                          prev16,
                          songNotes[ni].tremoloAmplitude > 0f,
                        )
                      } else {
                        DurationMarkup()
                      }
                    val markup =
                      if (kinkoTimingSong != null && ni >= 0 && card.type != CardType.DURATION) {
                        baseMarkup.copy(
                          kinkoBeatPoints = kinkoTimingSong.kinkoBeatPointsForNote(ni),
                          hasKinkoSourceTiming = true,
                        )
                      } else {
                        baseMarkup
                      }

                    fun getCardProg(
                      total: Float,
                      sIdx: Int,
                    ): Float {
                      if (sIdx == -1) return total
                      val duration = songNotes[ni].noteDuration
                      val noteCards =
                        (if (isTozan) (duration + 3) / 4 else duration / 4).coerceAtLeast(1)
                      if (noteCards <= 1) return total
                      val start = sIdx.toFloat() / noteCards
                      return ((total - start) * noteCards).coerceIn(0f, 1f)
                    }

                    val cardEndUnits =
                      if (ni >= 0) {
                        noteStartUnits[ni] + card.subIdx * 4 + card.units
                      } else {
                        0
                      }
                    val pbProg =
                      if (uiState.playbackNoteIndex == ni) {
                        getCardProg(uiState.playbackProgress, subIdx)
                      } else if (uiState.playbackNoteIndex > ni) {
                        1f
                      } else {
                        0f
                      }

                    val paProg =
                      if (uiState.playAlongNoteIndex == ni) {
                        getCardProg(uiState.playAlongProgress, subIdx)
                      } else if (uiState.playAlongNoteIndex > ni) {
                        1f
                      } else {
                        0f
                      }

                    NoteColumnCard(
                      type = card.type,
                      note =
                        if (card.type == CardType.DURATION && ni >= 0) {
                          songNotes[ni]
                        } else {
                          card.note
                        },
                      duration = card.duration,
                      showRegister = ni >= 0 && showReg[ni] && card.type == CardType.NOTE,
                      isCurrent = (ni == currentNoteIndex),
                      isPlayed = (ni < currentNoteIndex),
                      playbackProgress = pbProg,
                      isRepeat = notation.useRepeatGlyph() && ni >= 0 && isRep[ni] && card.type == CardType.NOTE,
                      markup = markup,
                      notation = notation,
                      playAlongProgress = paProg,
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
                      length = uiState.selectedLength,
                      hyoshiSenAtEnd =
                        isTozan &&
                          card.units > 0 &&
                          cardEndUnits % measureUnits == 0,
                      expressionStartInSixteenths = card.subIdx * 4,
                      expressionSpanInSixteenths = card.units,
                      showSilentBeatMarkers = uiState.showSilentBeatMarkers,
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

          if (verticalScrollingEnabled) {
            CommonVerticalScrollbar(
              scrollState = vScroll,
              modifier = Modifier.align(Alignment.CenterStart).fillMaxHeight(),
            )
          }
          if (verticalScrollingEnabled) {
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
}

private fun getMyoanNoteHeight(
  noteDuration: Int,
  baseH: Dp,
): Dp = (baseH * (noteDuration / 4f).coerceAtLeast(0.5f)).coerceAtLeast(34.dp)

private fun getChikuhoNoteHeight(
  noteDuration: Int,
  baseH: Dp,
): Dp = (baseH * chikuhoDurationScale(noteDuration)).coerceAtLeast(30.dp)

private fun getNoteHeight(
  noteDuration: Int,
  baseH: Dp,
): Dp =
  when (noteDuration) {
    1 -> 30.dp
    2 -> 30.dp
    else -> baseH
  }

private fun getPauseHeight(
  pauseDuration: Int,
  cardSize: CardSize,
  baseH: Dp,
): Dp =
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
