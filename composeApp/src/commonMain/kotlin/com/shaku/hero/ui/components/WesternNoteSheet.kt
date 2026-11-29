package com.shaku.hero.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import com.shaku.hero.audio.withPhraseBreathPauses
import com.shaku.hero.data.NoteFrequencyConverter
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.TimeSignature
import com.shaku.hero.data.notation.MeasureCalculator
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.abs

private data class WesternElementInfo(
  val ni: Int,
  val note: ShakuhachiNoteWithRegister,
  val isPause: Boolean,
  val width: Dp,
  val barAfterThis: Boolean,
  val isLastSegment: Boolean,
)

@Composable
fun WesternNoteSheet(
  uiState: SongPlaybackUiState,
  onNoteClick: ((Int) -> Unit)? = null,
  onNoteLongClick: ((Int) -> Unit)? = null,
  verticalScrollingEnabled: Boolean = true,
) {
  NotationScale(uiState.notation) {
    WesternNoteSheetContent(uiState, onNoteClick, onNoteLongClick, verticalScrollingEnabled)
  }
}

@Composable
private fun WesternNoteSheetContent(
  uiState: SongPlaybackUiState,
  onNoteClick: ((Int) -> Unit)?,
  onNoteLongClick: ((Int) -> Unit)?,
  verticalScrollingEnabled: Boolean,
) {
  val notationFontFamily = LocalNotationFontFamily.current
  val songNotes = uiState.songNotes
  val currentNoteIndex = uiState.currentNoteIndex
  val selectedLength = uiState.selectedLength
  val selectedSong = uiState.selectedSong
  val timeSignature = selectedSong?.timeSignature ?: TimeSignature.COMMON_TIME
  val timeSignatureChanges =
    remember(songNotes, selectedSong) {
      if (songNotes.any { it.note == ShakuhachiNote.PHRASE_END && it.noteDuration > 0 }) {
        selectedSong?.withPhraseBreathPauses()?.timeSignatureChanges.orEmpty()
      } else {
        selectedSong?.timeSignatureChanges.orEmpty()
      }
    }
  val measureBoundaries =
    remember(songNotes, timeSignature, timeSignatureChanges) {
      MeasureCalculator.getMeasureBoundaries(songNotes, timeSignature, timeSignatureChanges)
    }
  val tiedNoteSegments =
    remember(songNotes, timeSignature, timeSignatureChanges) {
      MeasureCalculator.getTiedNoteSegments(songNotes, timeSignature, timeSignatureChanges)
    }
  val unitWidth = 20.dp
  val minSymbolWidth = 40.dp
  val symbolWidth = 40.dp

  val elements =
    remember(songNotes, timeSignature, timeSignatureChanges, tiedNoteSegments) {
      val list = mutableListOf<WesternElementInfo>()
      var cumulativeDuration = 0
      songNotes.forEachIndexed { i, note ->
        val segments =
          if (note.note == ShakuhachiNote.PHRASE_END) {
            listOf(MeasureCalculator.TiedNoteSegment(i, note.noteDuration, true, true))
          } else {
            tiedNoteSegments[i] ?: listOf(MeasureCalculator.TiedNoteSegment(i, note.noteDuration, true, true))
          }
        var segmentStart = 0
        segments.forEach { segment ->
          val segmentEnd = segmentStart + segment.noteDuration
          val segmentStartProgress =
            if (note.noteDuration > 0) {
              segmentStart.toDouble() / note.noteDuration
            } else {
              0.0
            }
          val segmentEndProgress =
            if (note.noteDuration > 0) {
              segmentEnd.toDouble() / note.noteDuration
            } else {
              1.0
            }
          val segmentNote =
            note
              .volumeSegment(segmentStartProgress, segmentEndProgress)
              .copy(noteDuration = segment.noteDuration)
          segmentStart = segmentEnd
          cumulativeDuration += segment.noteDuration
          val isPhraseEnd = note.note == ShakuhachiNote.PHRASE_END
          val width =
            if (isPhraseEnd) {
              12.dp
            } else {
              (segment.noteDuration * unitWidth.value).dp.coerceAtLeast(minSymbolWidth)
            }
          list.add(
            WesternElementInfo(
              ni = i,
              note = segmentNote,
              isPause = note.note == ShakuhachiNote.REST,
              width = width,
              barAfterThis = cumulativeDuration in measureBoundaries,
              isLastSegment = segment.isLast,
            ),
          )
        }
      }
      list
    }

  val scrollState = rememberScrollState()
  val rowHeight = 60.dp
  val density = LocalDensity.current

  val containerModifier =
    if (verticalScrollingEnabled) {
      Modifier.fillMaxSize()
    } else {
      Modifier.fillMaxWidth()
    }

  BoxWithConstraints(modifier = containerModifier) {
    val constraints = this
    val maxWidth = constraints.maxWidth

    val rows =
      remember(elements, maxWidth) {
        val result = mutableListOf<List<WesternElementInfo>>()
        var currentRow = mutableListOf<WesternElementInfo>()
        var currentRowWidth = 0.dp
        val clefWidth = 50.dp
        val rowPadding = 30.dp

        elements.forEach { info ->
          val currentClefWidth = if (result.isEmpty() && currentRow.isEmpty()) clefWidth else 20.dp
          val available = maxWidth - currentClefWidth - rowPadding - 16.dp

          if (currentRowWidth + info.width > available && currentRow.isNotEmpty()) {
            result.add(currentRow)
            currentRow = mutableListOf()
            currentRowWidth = 0.dp
          }
          currentRow.add(info)
          currentRowWidth += info.width
        }
        if (currentRow.isNotEmpty()) result.add(currentRow)
        result
      }

    LaunchedEffect(currentNoteIndex) {
      val elementIdx = elements.indexOfFirst { it.ni == currentNoteIndex }
      if (elementIdx >= 0) {
        var count = 0
        val rowIndex =
          rows.indexOfFirst { row ->
            val inThisRow = elementIdx >= count && elementIdx < count + row.size
            count += row.size
            inThisRow
          }
        if (rowIndex >= 0) {
          val targetY = rowIndex * rowHeight.value
          val viewportHeight = constraints.maxHeight.value
          val currentScroll = scrollState.value / density.density

          if (targetY < currentScroll || targetY + rowHeight.value > currentScroll + viewportHeight) {
            scrollState.animateScrollTo((targetY * density.density).toInt())
          }
        }
      }
    }

    Box(modifier = containerModifier) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .then(if (verticalScrollingEnabled) Modifier.verticalScroll(scrollState) else Modifier)
            .padding(8.dp),
      ) {
        rows.forEachIndexed { rowIndex, rowElements ->
          Box(modifier = Modifier.fillMaxWidth().height(rowHeight)) {
            StaffBackground()
            val rowStartOffset = if (rowIndex == 0) 50.dp else 25.dp
            if (rowIndex == 0) {
              TrebleClef(modifier = Modifier.width(50.dp).fillMaxHeight())
            }

            Row(
              modifier =
                Modifier
                  .fillMaxSize()
                  .padding(start = rowStartOffset),
            ) {
              rowElements.forEach { info ->
                val ni = info.ni
                val isCurrent = ni == currentNoteIndex
                val isPlayed = ni < currentNoteIndex
                val pbProg =
                  if (uiState.playbackNoteIndex == ni) {
                    uiState.playbackProgress
                  } else if (uiState.playbackNoteIndex > ni) {
                    1f
                  } else {
                    0f
                  }

                val paProg =
                  if (uiState.playAlongNoteIndex == ni) {
                    uiState.playAlongProgress
                  } else if (uiState.playAlongNoteIndex > ni) {
                    1f
                  } else {
                    0f
                  }
                val isLoopEndpoint =
                  uiState.loopStartIndex != null &&
                    uiState.loopEndIndex != null &&
                    (ni == uiState.loopStartIndex || ni == uiState.loopEndIndex)

                Box(
                  modifier =
                    Modifier
                      .width(info.width)
                      .fillMaxHeight()
                      .background(
                        if (isLoopEndpoint) MaterialTheme.colors.secondary.copy(alpha = 0.16f) else Color.Transparent,
                      ),
                ) {
                  when {
                    info.note.note == ShakuhachiNote.PHRASE_END ->
                      PhraseEndLine(modifier = Modifier.fillMaxSize(), hasBreathPause = info.note.noteDuration > 0)

                    info.isPause ->
                      PauseOnStaff(
                        note = info.note,
                        length = selectedLength,
                        playbackProgress = pbProg,
                        playAlongProgress = paProg,
                        isPlayed = isPlayed,
                        onClick = onNoteClick?.let { callback -> { callback(ni) } },
                        onLongClick = onNoteLongClick?.let { callback -> { callback(ni) } },
                        modifier = Modifier.fillMaxSize(),
                      )

                    else -> {
                      val pitch =
                        ShakuhachiPitchDatabase
                          .getPitches(
                            selectedLength,
                            info.note.register,
                          ).find { it.note == info.note.note }
                      val midiNote =
                        if (pitch != null) {
                          NoteFrequencyConverter.frequencyToMidiNote(pitch.frequency)
                        } else {
                          60
                        }

                      Row(modifier = Modifier.fillMaxSize()) {
                        NoteSymbol(
                          note = info.note,
                          length = selectedLength,
                          midiNote = midiNote,
                          noteDuration = info.note.noteDuration,
                          isCurrent = isCurrent,
                          isPlayed = isPlayed,
                          hasTie = !info.isLastSegment,
                          onClick = onNoteClick?.let { callback -> { callback(ni) } },
                          onLongClick = onNoteLongClick?.let { callback -> { callback(ni) } },
                          modifier = Modifier.width(symbolWidth).fillMaxHeight(),
                          fontFamily = notationFontFamily,
                        )
                        NoteSpace(
                          playbackProgress = pbProg,
                          playAlongProgress = paProg,
                          modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                      }
                    }
                  }
                  if (info.barAfterThis) {
                    MeasureBarLine(
                      modifier = Modifier.align(Alignment.CenterEnd).width(3.dp).fillMaxHeight(),
                    )
                  }
                }
              }
            }
          }
        }
      }

      if (verticalScrollingEnabled) {
        CommonVerticalScrollbar(
          scrollState = scrollState,
          modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
        )
      }
    }
  }
}

@Composable
private fun StaffBackground() {
  val lineColor = MaterialTheme.colors.onSurface.copy(alpha = 0.2f)
  Canvas(modifier = Modifier.fillMaxSize()) {
    val spacing = 8.dp.toPx()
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
private fun TrebleClef(modifier: Modifier) {
  Box(modifier = modifier, contentAlignment = Alignment.Center) {
    Text(
      "𝄞",
      fontSize = 38.sp,
      color = MaterialTheme.colors.onSurface,
    )
  }
}

@Composable
private fun MeasureBarLine(modifier: Modifier) {
  val lineColor = MaterialTheme.colors.onSurface.copy(alpha = 0.5f)
  Canvas(modifier = modifier) {
    val spacing = 8.dp.toPx()
    val centerY = size.height / 2
    drawLine(
      color = lineColor,
      start = Offset(size.width / 2, centerY - 2 * spacing),
      end = Offset(size.width / 2, centerY + 2 * spacing),
      strokeWidth = 1.dp.toPx(),
    )
  }
}

@Composable
private fun PhraseEndLine(
  modifier: Modifier,
  hasBreathPause: Boolean,
) {
  val lineColor = MaterialTheme.colors.onSurface.copy(alpha = 0.5f)
  Canvas(modifier = modifier) {
    val spacing = 8.dp.toPx()
    val centerY = size.height / 2
    val topY = centerY - 2 * spacing
    val bottomY = centerY + 2 * spacing
    val x1 = size.width / 2 - 2.dp.toPx()
    val x2 = size.width / 2 + 2.dp.toPx()
    if (hasBreathPause) {
      drawLine(
        color = lineColor,
        start = Offset(size.width / 2, topY),
        end = Offset(size.width / 2, bottomY),
        strokeWidth = 2.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())),
      )
      return@Canvas
    }
    drawLine(
      color = lineColor,
      start = Offset(x1, topY),
      end = Offset(x1, bottomY),
      strokeWidth = 1.dp.toPx(),
    )
    drawLine(
      color = lineColor,
      start = Offset(x2, topY),
      end = Offset(x2, bottomY),
      strokeWidth = 1.dp.toPx(),
    )
  }
}

@Composable
private fun PauseOnStaff(
  note: ShakuhachiNoteWithRegister,
  length: ShakuhachiLength,
  playbackProgress: Float,
  playAlongProgress: Float,
  isPlayed: Boolean,
  onClick: (() -> Unit)?,
  onLongClick: (() -> Unit)?,
  modifier: Modifier,
) {
  val color =
    if (isPlayed) MaterialTheme.colors.onSurface.copy(alpha = 0.3f) else MaterialTheme.colors.onSurface
  val playbackColor = MaterialTheme.colors.primary.copy(alpha = 0.15f)
  val playAlongColor = MaterialTheme.colors.secondary.copy(alpha = 0.15f)
  val hoverColor = MaterialTheme.colors.primary.copy(alpha = 0.1f)
  val interactionSource = remember { MutableInteractionSource() }
  val isHovered by interactionSource.collectIsHoveredAsState()

  val interactionModifier =
    if (onClick != null || onLongClick != null) {
      Modifier.combinedClickable(
        onClick = { onClick?.invoke() },
        onLongClick = onLongClick,
      )
    } else {
      Modifier
    }
  Box(
    modifier = modifier.hoverable(interactionSource = interactionSource).then(interactionModifier),
  ) {
    Canvas(
      modifier = Modifier.fillMaxSize(),
    ) {
      val spacing = 8.dp.toPx()
      val centerY = size.height / 2
      val startX = 0f
      val pauseWidth = spacing * 1.5f

      // Hover highlight centered on pause
      if (isHovered) {
        val hoverPadding = spacing * 0.3f
        val highlightWidth = pauseWidth + hoverPadding * 2
        val highlightX = startX - highlightWidth / 2
        drawRoundRect(
          color = hoverColor,
          topLeft = Offset(highlightX, 0f),
          size = Size(highlightWidth, size.height),
          cornerRadius = CornerRadius(8.dp.toPx()),
        )
      }

      // Progress backgrounds
      if (playbackProgress > 0f) {
        drawRect(
          playbackColor,
          Offset(startX, 0f),
          Size(size.width * playbackProgress, size.height / 2),
        )
      }
      if (playAlongProgress > 0f) {
        drawRect(
          playAlongColor,
          Offset(startX, size.height / 2),
          Size(size.width * playAlongProgress, size.height / 2),
        )
      }

      drawPauseSymbol(centerY, note.noteDuration, spacing, color, startX)
    }

    if (isHovered) {
      Popup(
        alignment = Alignment.TopCenter,
        offset = IntOffset(0, (-40).dp.value.toInt()),
      ) {
        NoteInfoTooltip(note, length)
      }
    }
  }
}

@Composable
private fun NoteSymbol(
  note: ShakuhachiNoteWithRegister,
  length: ShakuhachiLength,
  midiNote: Int,
  noteDuration: Int,
  isCurrent: Boolean,
  isPlayed: Boolean,
  hasTie: Boolean = false,
  onClick: (() -> Unit)?,
  onLongClick: (() -> Unit)?,
  modifier: Modifier,
  fontFamily: FontFamily,
) {
  val color =
    when {
      isCurrent -> MaterialTheme.colors.primary
      isPlayed -> MaterialTheme.colors.onSurface.copy(alpha = 0.3f)
      else -> MaterialTheme.colors.onSurface
    }
  val hoverColor = MaterialTheme.colors.primary.copy(alpha = 0.1f)
  val interactionSource = remember { MutableInteractionSource() }
  val isHovered by interactionSource.collectIsHoveredAsState()

  val textMeasurer = rememberTextMeasurer()

  val interactionModifier =
    if (onClick != null || onLongClick != null) {
      Modifier.combinedClickable(
        onClick = { onClick?.invoke() },
        onLongClick = onLongClick,
      )
    } else {
      Modifier
    }
  Box(
    modifier = modifier.hoverable(interactionSource = interactionSource).then(interactionModifier),
  ) {
    Canvas(
      modifier = Modifier.fillMaxSize(),
    ) {
      val spacing = 8.dp.toPx()
      val centerY = size.height / 2
      val startX = size.width / 2
      val ovalWidth = spacing * 1.2f
      val staffPos = getStaffPosition(midiNote)

      if (isHovered) {
        val hoverPadding = spacing * 0.5f
        val highlightWidth = ovalWidth + hoverPadding * 2
        val highlightX = startX - highlightWidth / 2
        drawRoundRect(
          color = hoverColor,
          topLeft = Offset(highlightX, 0f),
          size = Size(highlightWidth, size.height),
          cornerRadius = CornerRadius(8.dp.toPx()),
        )
      }

      val y = centerY - staffPos * (spacing / 2)
      drawLedgerLines(staffPos, centerY, spacing, color, startX)
      drawNoteSymbol(
        y,
        staffPos,
        midiNote,
        noteDuration,
        note.tremoloAmplitude,
        note.pitchBend,
        spacing,
        color,
        startX,
        hasTie,
        textMeasurer,
        note,
        fontFamily,
      )
    }

    if (isHovered) {
      Popup(
        alignment = Alignment.TopCenter,
        offset = IntOffset(0, (-40).dp.value.toInt()),
      ) {
        NoteInfoTooltip(note, length)
      }
    }
  }
}

@Composable
private fun NoteSpace(
  playbackProgress: Float,
  playAlongProgress: Float,
  modifier: Modifier = Modifier,
) {
  val playbackColor = MaterialTheme.colors.primary.copy(alpha = 0.15f)
  val playAlongColor = MaterialTheme.colors.secondary.copy(alpha = 0.15f)

  Canvas(modifier = modifier) {
    if (playbackProgress > 0f) {
      drawRect(playbackColor, Offset(0f, 0f), Size(size.width * playbackProgress, size.height / 2))
    }
    if (playAlongProgress > 0f) {
      drawRect(
        playAlongColor,
        Offset(0f, size.height / 2),
        Size(size.width * playAlongProgress, size.height / 2),
      )
    }
  }
}

private fun DrawScope.drawPauseSymbol(
  centerY: Float,
  duration: Int,
  spacing: Float,
  color: Color,
  x: Float,
) {
  val isDotted = duration in listOf(3, 6, 12, 24, 48, 96)
  val baseDuration = if (isDotted) (duration * 2) / 3 else duration
  val pauseWidth = spacing * 1.5f

  when {
    baseDuration >= 64 -> { // Whole pause
      drawRect(
        color,
        Offset(x - pauseWidth / 2, centerY - spacing),
        Size(pauseWidth, spacing * 0.8f),
      )
    }

    else -> { // Half pause
      drawRect(color, Offset(x - pauseWidth / 2, centerY), Size(pauseWidth, spacing * 0.8f))
    }
  }
}

private fun DrawScope.drawLedgerLines(
  staffPos: Int,
  centerY: Float,
  spacing: Float,
  color: Color,
  x: Float,
) {
  val lineHalfWidth = spacing * 0.8f
  if (staffPos <= -6) {
    for (i in -6 downTo staffPos step 2) {
      val y = centerY - i * (spacing / 2)
      drawLine(
        color.copy(alpha = 0.5f),
        Offset(x - lineHalfWidth, y),
        Offset(x + lineHalfWidth, y),
        1.dp.toPx(),
      )
    }
  } else if (staffPos >= 6) {
    for (i in 6..staffPos step 2) {
      val y = centerY - i * (spacing / 2)
      drawLine(
        color.copy(alpha = 0.5f),
        Offset(x - lineHalfWidth, y),
        Offset(x + lineHalfWidth, y),
        1.dp.toPx(),
      )
    }
  }
}

private fun DrawScope.drawNoteSymbol(
  y: Float,
  staffPos: Int,
  midiNote: Int,
  duration: Int,
  tremolo: Float,
  pitchBend: Float,
  spacing: Float,
  color: Color,
  x: Float,
  hasTie: Boolean = false,
  textMeasurer: TextMeasurer,
  note: ShakuhachiNoteWithRegister,
  fontFamily: FontFamily,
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

  val ovalWidth = spacing * 1.2f
  val ovalHeight = spacing * 0.8f

  // Accidentals
  val noteInOctave = midiNote % 12
  if (noteInOctave in listOf(1, 3, 6, 8, 10)) {
    val accX = x - ovalWidth * 1.1f
    val accY = y
    val accSize = spacing * 0.8f
    // Draw '#'
    drawLine(
      color,
      Offset(accX - accSize * 0.2f, accY - accSize * 0.5f),
      Offset(accX - accSize * 0.2f, accY + accSize * 0.5f),
      1.dp.toPx(),
    )
    drawLine(
      color,
      Offset(accX + accSize * 0.2f, accY - accSize * 0.5f),
      Offset(accX + accSize * 0.2f, accY + accSize * 0.5f),
      1.dp.toPx(),
    )
    drawLine(
      color,
      Offset(accX - accSize * 0.4f, accY - accSize * 0.2f),
      Offset(accX + accSize * 0.4f, accY - accSize * 0.3f),
      1.dp.toPx(),
    )
    drawLine(
      color,
      Offset(accX - accSize * 0.4f, accY + accSize * 0.3f),
      Offset(accX + accSize * 0.4f, accY + accSize * 0.2f),
      1.dp.toPx(),
    )
  }

  if (baseDuration >= 64) {
    drawRect(
      color,
      Offset(x - ovalWidth / 2, y - spacing * 0.5f),
      Size(ovalWidth, spacing),
      style = Stroke(width = 2.dp.toPx()),
    )
  } else if (baseDuration >= 32) {
    drawRect(
      color,
      Offset(x - ovalWidth / 2, y - spacing * 0.4f),
      Size(ovalWidth, ovalHeight),
      style = Stroke(width = 2.dp.toPx()),
    )
    drawLine(
      color,
      Offset(x - ovalWidth / 2 - 2f, y - spacing * 0.4f),
      Offset(x - ovalWidth / 2 - 2f, y + spacing * 0.4f),
      1.dp.toPx(),
    )
    drawLine(
      color,
      Offset(x + ovalWidth / 2 + 2f, y - spacing * 0.4f),
      Offset(x + ovalWidth / 2 + 2f, y + spacing * 0.4f),
      1.dp.toPx(),
    )
  } else {
    drawOval(
      color,
      Offset(x - ovalWidth / 2, y - ovalHeight / 2),
      Size(ovalWidth, ovalHeight),
      style = if (isHollow) Stroke(width = 2.dp.toPx()) else Fill,
    )
  }

  if (hasStem) {
    val stemUp = staffPos < 0
    val stemX = if (stemUp) x + ovalWidth / 2 else x - ovalWidth / 2
    val stemYEnd = if (stemUp) y - 3f * spacing else y + 3f * spacing
    if (tremolo > 0f || note.hasExpressionChanges()) {
      val path =
        Path().apply {
          moveTo(stemX, y)
          val segments = 12
          val dy = (stemYEnd - y) / segments
          for (i in 1..segments) {
            val segmentY = y + i * dy
            val expression = note.expressionAt(note.noteDuration.toDouble() * i / segments)
            val offsetX = (if (i % 2 == 1) spacing * 0.15f else -spacing * 0.15f) * expression
            lineTo(stemX + offsetX, segmentY)
          }
        }
      drawPath(path, color, style = Stroke(width = 1.5.dp.toPx()))
    } else {
      drawLine(color, Offset(stemX, y), Offset(stemX, stemYEnd), 1.5.dp.toPx())
    }
    for (i in 0 until flags) {
      val flagY = if (stemUp) stemYEnd + i * spacing * 0.5f else stemYEnd - i * spacing * 0.5f
      val path =
        Path().apply {
          moveTo(stemX, flagY)
          relativeQuadraticTo(
            spacing * 0.8f,
            spacing * (if (stemUp) 1f else -1f),
            spacing * 0.8f,
            spacing * 2f * (if (stemUp) 1f else -1f),
          )
        }
      drawPath(path, color, style = Stroke(width = 1.5.dp.toPx()))
    }
  }

  if (abs(pitchBend) > 0.1f) {
    val pbLineLen = spacing * 0.6f
    val pbStartX = x + ovalWidth * 0.5f
    val pbStartY = y + ovalHeight * 0.5f
    val pbEndX = pbStartX + pbLineLen
    val pbEndY = if (pitchBend > 0) pbStartY - pbLineLen else pbStartY + pbLineLen
    drawLine(color, Offset(pbStartX, pbStartY), Offset(pbEndX, pbEndY), strokeWidth = 2.dp.toPx())
  }

  if (isDotted) {
    val dotX = x + ovalWidth * 0.8f
    val dotY = if (staffPos % 2 == 0) y - spacing * 0.25f else y
    drawCircle(color, radius = spacing * 0.12f, center = Offset(dotX, dotY))
  }

  if (hasTie) {
    val stemUp = staffPos < 0
    val tieX = if (stemUp) x + ovalWidth * 0.6f else x - ovalWidth * 0.6f
    val tieY = y + if (stemUp) -spacing * 0.5f else spacing * 0.5f
    val tiePath =
      Path().apply {
        moveTo(tieX, tieY)
        quadraticTo(tieX + spacing * 0.3f, tieY - spacing * 0.2f, tieX + spacing * 0.6f, tieY)
        quadraticTo(tieX + spacing * 0.3f, tieY + spacing * 0.2f, tieX, tieY)
      }
    drawPath(tiePath, color, style = Stroke(width = 1.5.dp.toPx()))
  }

  // Draw strong attack indicator for Western notation
  if (note.attackStrength > 1.0f) {
    drawStrongAttackIndicator(y, staffPos, x, spacing, color, textMeasurer, fontFamily)
  }
}

private fun getStaffPosition(midiNote: Int): Int {
  val octave = midiNote / 12
  val noteInOctave = midiNote % 12
  val basePos =
    when (noteInOctave) {
      0, 1 -> -6
      2, 3 -> -5
      4 -> -4
      5, 6 -> -3
      7, 8 -> -2
      9, 10 -> -1
      11 -> 0
      else -> 0
    }
  return basePos + (octave - 5) * 7
}

private fun DrawScope.drawStrongAttackIndicator(
  y: Float,
  staffPos: Int,
  x: Float,
  spacing: Float,
  color: Color,
  textMeasurer: TextMeasurer,
  fontFamily: FontFamily,
) {
  // For Western notation, '>' is placed above if staff is pointing down (stem up),
  // or below if staff is pointing up (stem down)
  val stemUp = staffPos < 0
  val symbol = ">"
  val symbolSize = spacing * 0.8f

  val textLayoutResult =
    textMeasurer.measure(
      symbol,
      style = TextStyle(fontSize = symbolSize.sp, color = color, fontFamily = fontFamily),
    )

  val yPosition =
    if (stemUp) {
      // Place above the note
      y - spacing * 1.5f
    } else {
      // Place below the note
      y + spacing * 1.5f
    }

  drawText(
    textLayoutResult,
    topLeft = Offset(x - textLayoutResult.size.width / 2, yPosition),
  )
}
