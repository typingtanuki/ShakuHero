package com.shaku.hero.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import com.shaku.hero.data.KinkoBeatSide
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.notation.CardSize
import com.shaku.hero.data.notation.DotSide
import com.shaku.hero.data.notation.DurationMarkup
import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.notation.RegisterGlyphSet
import com.shaku.hero.data.notation.ShakuhachiNotation
import com.shaku.hero.data.notation.TickType
import com.shaku.hero.data.notation.isMyoan
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.abs

/**
 * Individual note card with hole states
 */
enum class CardType {
  NOTE,
  DURATION,
  PAUSE,
  PHRASE_END,
  GAP,
}

/**
 * Note column card for right-to-left hero mode.
 */
@Composable
fun NoteColumnCard(
  modifier: Modifier = Modifier,
  type: CardType,
  note: ShakuhachiNoteWithRegister?,
  duration: Int,
  showRegister: Boolean,
  isCurrent: Boolean,
  isPlayed: Boolean,
  playbackProgress: Float = 0f,
  playAlongProgress: Float = 0f,
  isRepeat: Boolean = false,
  markup: DurationMarkup,
  notation: ShakuhachiNotation,
  onClick: (() -> Unit)? = null,
  isLoopEndpoint: Boolean = false,
  onLongClick: (() -> Unit)? = null,
  showPillBackground: Boolean = false,
  matchProgress: Float = 0f,
  length: ShakuhachiLength? = null,
  hyoshiSenAtEnd: Boolean = false,
  expressionStartInSixteenths: Int = 0,
  expressionSpanInSixteenths: Int = duration,
  showSilentBeatMarkers: Boolean = true,
) {
  val colors = MaterialTheme.colors
  val primaryColor = colors.primary
  val secondaryColor = colors.secondary
  val onSurfaceColor = colors.onSurface
  val textMeasurer = rememberTextMeasurer()
  val fontFamily = LocalNotationFontFamily.current

  val interactionSource = remember { MutableInteractionSource() }
  val isHovered by interactionSource.collectIsHoveredAsState()

  val cardWidth =
    when (notation.cardSize()) {
      CardSize.FIXED -> 40.dp
      CardSize.SEMI_PROPORTIONAL -> if (duration >= 4) 45.dp else 35.dp
      CardSize.PROPORTIONAL -> (20 + duration * 5).dp.coerceAtMost(60.dp)
    }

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
    modifier = modifier.hoverable(interactionSource).then(interactionModifier),
  ) {
    Canvas(
      modifier = Modifier.fillMaxSize(),
    ) {
      if (type == CardType.GAP) return@Canvas
      if (isLoopEndpoint) drawRect(colors.secondary.copy(alpha = 0.16f))
      if (type == CardType.PHRASE_END) {
        val color = onSurfaceColor.copy(alpha = 0.5f)
        if ((note?.noteDuration ?: 0) > 0) {
          val centerY = size.height / 2
          drawLine(
            color = color,
            start = Offset(4.dp.toPx(), centerY),
            end = Offset(size.width - 4.dp.toPx(), centerY),
            strokeWidth = 2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())),
          )
        } else if (notation.noteGlyphSet().isMyoan()) {
          val center = Offset(size.width / 2, size.height / 2)
          if (note?.myoanDoubleBarEnd == true) {
            drawLine(
              color,
              Offset(4.dp.toPx(), center.y - 2.dp.toPx()),
              Offset(size.width - 4.dp.toPx(), center.y - 2.dp.toPx()),
              1.dp.toPx(),
            )
            drawLine(
              color,
              Offset(4.dp.toPx(), center.y + 2.dp.toPx()),
              Offset(size.width - 4.dp.toPx(), center.y + 2.dp.toPx()),
              1.dp.toPx(),
            )
          } else {
            drawCircle(color, 7.dp.toPx(), center, style = Stroke(width = 2.dp.toPx()))
          }
        } else if (notation.noteGlyphSet() == NoteGlyphSet.TOZAN_KANA) {
          val center = Offset(size.width / 2, size.height / 2)
          drawCircle(color, 7.dp.toPx(), center, style = Stroke(width = 2.dp.toPx()))
          drawCircle(color, 4.dp.toPx(), center, style = Stroke(width = 1.dp.toPx()))
        } else {
          drawLine(
            color = color,
            start = Offset(4.dp.toPx(), size.height / 2),
            end = Offset(size.width - 4.dp.toPx(), size.height / 2),
            strokeWidth = 1.dp.toPx(),
          )
        }
        return@Canvas
      }

      if (showPillBackground) {
        drawPillBackground(onSurfaceColor, matchProgress, primaryColor)
      } else {
        drawProgressBackgrounds(playbackProgress, playAlongProgress)
      }

      val indicatorColor =
        when {
          isCurrent && type == CardType.DURATION -> primaryColor
          isPlayed -> onSurfaceColor.copy(alpha = 0.3f)
          else -> onSurfaceColor.copy(alpha = 0.75f)
        }

      if (notation.noteGlyphSet() != NoteGlyphSet.FUHOU_KANA) drawTicks(markup, indicatorColor)
      drawDurationLines(
        markup,
        note,
        duration,
        indicatorColor,
        type,
        notation,
        expressionStartInSixteenths,
        expressionSpanInSixteenths,
      )
      drawTozanOrnaments(note, notation, type, indicatorColor, textMeasurer, fontFamily)
      if (notation.noteGlyphSet().isMyoan() && type == CardType.NOTE && note != null && note.noteDuration > 4) {
        drawLine(
          indicatorColor,
          Offset(size.width / 2, 28.dp.toPx()),
          Offset(size.width / 2, size.height),
          strokeWidth = 1.dp.toPx(),
        )
      }

      if (markup.dots.isNotEmpty() || markup.hasKinkoSourceTiming) {
        drawSideDots(markup, secondaryColor, type, duration, notation, textMeasurer, showSilentBeatMarkers, fontFamily)
      }

      if (type == CardType.NOTE && note != null && abs(note.pitchBend) > 0.0f) {
        drawPitchBend(note, secondaryColor)
      }

      if (showRegister && note != null) {
        drawRegisterLabel(note, notation, secondaryColor, textMeasurer, fontFamily)
      }

      val textColor =
        when {
          isCurrent -> primaryColor
          isPlayed -> onSurfaceColor.copy(alpha = 0.3f)
          else -> onSurfaceColor.copy(alpha = 0.85f)
        }

      if (isRepeat) {
        drawRepeat(textColor, textMeasurer, fontFamily)
      } else if (note?.breathPause == true && type == CardType.PAUSE) {
        drawBreathPause(textColor, textMeasurer, fontFamily)
      } else if (type == CardType.PAUSE && note != null && notation.noteGlyphSet().isMyoan()) {
        drawCircle(textColor, 4.dp.toPx(), Offset(size.width / 2, size.height / 2), style = Stroke(width = 1.5.dp.toPx()))
      } else if (markup.showPauseCircle && type == CardType.PAUSE) {
        drawPause(
          textColor,
        )
      } else if (note != null && note.note != ShakuhachiNote.PHRASE_END && type != CardType.DURATION && type != CardType.PAUSE) {
        drawMainNote(
          note,
          textColor,
          notation,
          textMeasurer,
          fontFamily,
        )
        // Draw strong attack indicator for Kinko notation
        if (type == CardType.NOTE && note.attackStrength > 1.0f) {
          drawStrongAttackIndicator(
            textColor,
            notation.noteGlyphSet() == NoteGlyphSet.TOZAN_KANA ||
              notation.noteGlyphSet() == NoteGlyphSet.FUHOU_KANA ||
              notation.noteGlyphSet().isMyoan(),
          )
        }
      }

      drawMeri(
        note.takeIf { type == CardType.NOTE },
        onSurfaceColor,
        notation,
        textMeasurer,
        fontFamily,
      )
      if (hyoshiSenAtEnd) {
        drawLine(
          color = indicatorColor,
          start = Offset(0f, size.height - 1.dp.toPx()),
          end = Offset(size.width, size.height - 1.dp.toPx()),
          strokeWidth = 2.dp.toPx(),
        )
      }
    }

    if (isHovered && type == CardType.NOTE && note != null && length != null && note.note != ShakuhachiNote.PHRASE_END) {
      Popup(
        alignment = Alignment.TopEnd,
        offset = IntOffset(x = (-40).dp.value.toInt(), y = 0),
      ) {
        NoteInfoTooltip(note, length, glyphSet = notation.noteGlyphSet())
      }
    }
  }
}

private fun DrawScope.drawPillBackground(
  onSurfaceColor: Color,
  matchProgress: Float,
  primaryColor: Color,
) {
  val horizontalPadding = 4.dp.toPx()
  val verticalPadding = 2.dp.toPx()
  val cornerRadius = 30.dp.toPx()
  val pillRect =
    Rect(
      horizontalPadding,
      verticalPadding,
      size.width - horizontalPadding,
      size.height - verticalPadding,
    )
  val pillPath =
    Path().apply {
      addRoundRect(RoundRect(pillRect, cornerRadius, cornerRadius))
    }

  drawRoundRect(
    color = onSurfaceColor.copy(alpha = 0.05f),
    topLeft = pillRect.topLeft,
    size = pillRect.size,
    cornerRadius = CornerRadius(cornerRadius),
  )

  if (matchProgress > 0f) {
    val displayProgress = if (matchProgress >= 0.9f) 1f else matchProgress
    clipPath(pillPath) {
      drawRect(
        color = primaryColor.copy(alpha = 0.2f),
        topLeft = pillRect.topLeft,
        size =
          Size(
            pillRect.width,
            pillRect.height * displayProgress,
          ),
      )
    }
  }
}

private fun DrawScope.drawProgressBackgrounds(
  playbackProgress: Float,
  playAlongProgress: Float,
) {
  if (playbackProgress > 0f) {
    drawRect(
      color = Color(0x202196F3),
      topLeft = Offset(0f, 0f),
      size = Size(size.width / 2, size.height * playbackProgress),
    )
  }
  if (playAlongProgress > 0f) {
    drawRect(
      color = Color(0x204CAF50),
      topLeft = Offset(size.width / 2, 0f),
      size = Size(size.width / 2, size.height * playAlongProgress),
    )
  }
}

private fun DrawScope.drawTicks(
  markup: DurationMarkup,
  indicatorColor: Color,
) {
  var y = 2.0f

  markup.ticks.forEach { tick ->
    val tickWidth = 8.dp.toPx()
    val tickThickness = 2.dp.toPx()
    val x = size.width

    if (tick.type == TickType.HORIZONTAL) {
      drawLine(
        color = indicatorColor,
        start = Offset(x, y),
        end = Offset(x - tickWidth, y),
        strokeWidth = tickThickness,
      )
      y += tickThickness + 2
    } else if (tick.type == TickType.VERTICAL) {
      drawLine(
        color = indicatorColor,
        start = Offset(x, y),
        end = Offset(x, y + tickWidth),
        strokeWidth = tickThickness,
      )
      y += tickWidth + 2
    }
  }
}

private fun DrawScope.drawDurationLines(
  markup: DurationMarkup,
  note: ShakuhachiNoteWithRegister?,
  duration: Int,
  indicatorColor: Color,
  type: CardType,
  notation: ShakuhachiNotation,
  expressionStartInSixteenths: Int,
  expressionSpanInSixteenths: Int,
) {
  val showsChikuhoBackbone =
    type == CardType.NOTE || type == CardType.DURATION || (type == CardType.PAUSE && note?.breathPause != true)
  if (notation.noteGlyphSet() == NoteGlyphSet.FUHOU_KANA && showsChikuhoBackbone) {
    val centerX = size.width / 2
    drawLine(indicatorColor, Offset(centerX, 0f), Offset(centerX, size.height), strokeWidth = 1.dp.toPx())
    val branchCount = markup.ticks.size
    for (branch in 0 until branchCount) {
      val completedUnits = duration / 4 * 4
      val remainder = duration % 4
      val y =
        if (remainder > 0) {
          size.height * (completedUnits + remainder * (branch + 1).toFloat() / (branchCount + 1)) / duration
        } else {
          size.height * (branch + 1) / (branchCount + 1)
        }
      drawLine(
        indicatorColor,
        Offset(centerX, y),
        Offset(centerX + 8.dp.toPx(), y),
        strokeWidth = 1.dp.toPx(),
      )
    }
    return
  }
  if (notation.noteGlyphSet() == NoteGlyphSet.TOZAN_KANA && (type == CardType.NOTE || type == CardType.DURATION)) {
    drawLine(
      color = indicatorColor,
      start = Offset(size.width / 2, 0f),
      end = Offset(size.width / 2, size.height),
      strokeWidth = if (type == CardType.DURATION) 2f else 1f,
    )
    return
  }

  // Kinko duration lines
  if (markup.lineCount > 0 || markup.isTremolo || ((note?.tremoloAmplitude ?: 0f) > 0f) || note?.hasExpressionChanges() == true) {
    val centerX = size.width / 2
    if (markup.isTremolo || ((note?.tremoloAmplitude ?: 0f) > 0f) || note?.hasExpressionChanges() == true) {
      val path =
        Path().apply {
          moveTo(centerX, 0f)
          val segments = 12
          val dy = size.height / segments
          for (i in 1..segments) {
            val expression =
              note?.expressionAt(expressionStartInSixteenths + expressionSpanInSixteenths.toDouble() * i / segments) ?: 1f
            val offsetX = (if (i % 2 == 1) 3f else -3f) * expression
            lineTo(centerX + offsetX, i * dy)
          }
        }
      drawPath(
        path,
        indicatorColor,
        style = Stroke(width = if (type == CardType.DURATION) 2f else 1f),
      )
    } else if (markup.lineCount == 1) {
      drawLine(
        color = indicatorColor,
        start = Offset(centerX, 0f),
        end = Offset(centerX, size.height),
        strokeWidth = if (type == CardType.DURATION) 2f else 1f,
      )
    } else if (markup.lineCount == 2) {
      drawLine(
        color = indicatorColor,
        start = Offset(centerX - 2f, 0f),
        end = Offset(centerX - 2f, size.height),
        strokeWidth = 1f,
      )
      drawLine(
        color = indicatorColor,
        start = Offset(centerX + 2f, 0f),
        end = Offset(centerX + 2f, size.height),
        strokeWidth = 1f,
      )
    }
  }
}

private fun DrawScope.drawSideDots(
  markup: DurationMarkup,
  secondaryColor: Color,
  type: CardType,
  duration: Int,
  notation: ShakuhachiNotation,
  textMeasurer: TextMeasurer,
  showSilentBeatMarkers: Boolean,
  fontFamily: FontFamily,
) {
  if (type == CardType.DURATION) {
    return
  }
  if (markup.hasKinkoSourceTiming) {
    if (duration <= 0) return
    markup.kinkoBeatPoints.filter { !it.silent || showSilentBeatMarkers }.forEach { beatPoint ->
      val symbol = if (beatPoint.silent) "△" else "•"
      val markerColor = if (beatPoint.silent) secondaryColor.copy(alpha = 0.45f) else secondaryColor
      val textLayoutResult = textMeasurer.measure(symbol, style = TextStyle(fontSize = 10.sp, color = markerColor))
      val y = size.height * beatPoint.positionInSixteenths / duration - textLayoutResult.size.height / 2f
      val x =
        if (beatPoint.side == KinkoBeatSide.DOWNBEAT) {
          size.width - textLayoutResult.size.width - 2.dp.toPx()
        } else {
          2.dp.toPx()
        }
      drawText(
        textLayoutResult,
        topLeft = Offset(x, y.coerceIn(0f, (size.height - textLayoutResult.size.height).coerceAtLeast(0f))),
      )
    }
    return
  }

  val dotsLeft = markup.dots.filter { it.side == DotSide.LEFT }
  val dotsRight = markup.dots.filter { it.side == DotSide.RIGHT }
  if (type == CardType.PAUSE && notation.noteGlyphSet() == NoteGlyphSet.FUHOU_KANA && duration > 0) {
    dotsRight.forEachIndexed { index, dot ->
      val textLayoutResult =
        textMeasurer.measure(
          dot.symbol,
          style = TextStyle(fontSize = 7.sp, color = secondaryColor, lineHeight = 7.sp, fontFamily = fontFamily),
        )
      drawText(
        textLayoutResult,
        topLeft =
          Offset(
            size.width - textLayoutResult.size.width - 2.dp.toPx(),
            size.height * ((index * 4 + 2).toFloat() / duration) - textLayoutResult.size.height / 2,
          ),
      )
    }
    return
  }
  val topPadding = 24.dp.toPx()
  val horizontalPadding = 2.dp.toPx()

  // Draw right dots
  if (dotsRight.isNotEmpty()) {
    var yOffset = topPadding
    dotsRight.forEach { dot ->
      val textLayoutResult =
        textMeasurer.measure(
          dot.symbol,
          style =
            TextStyle(
              fontSize = if (type == CardType.PAUSE) 7.sp else 14.sp,
              color = secondaryColor,
              lineHeight = if (type == CardType.PAUSE) 7.sp else 10.sp,
              fontFamily = fontFamily,
            ),
        )
      drawText(
        textLayoutResult,
        topLeft =
          Offset(
            size.width - textLayoutResult.size.width - horizontalPadding,
            yOffset,
          ),
      )
      yOffset += textLayoutResult.size.height - 2.dp.toPx()
    }
  }

  // Draw left dots
  var yOffset = topPadding
  dotsLeft.forEach { dot ->
    val textLayoutResult =
      textMeasurer.measure(
        dot.symbol,
        style =
          TextStyle(
            fontSize = if (type == CardType.PAUSE) 7.sp else 14.sp,
            color = secondaryColor,
            lineHeight = if (type == CardType.PAUSE) 7.sp else 10.sp,
            fontFamily = fontFamily,
          ),
      )
    drawText(textLayoutResult, topLeft = Offset(horizontalPadding, yOffset))
    yOffset += textLayoutResult.size.height - 2.dp.toPx()
  }
}

private fun DrawScope.drawPitchBend(
  note: ShakuhachiNoteWithRegister?,
  secondaryColor: Color,
) {
  val topPadding = 24.dp.toPx()
  val horizontalPadding = 2.dp.toPx()

  if (note != null && abs(note.pitchBend) > 0.1f) {
    val pbLineLen = 6.dp.toPx()
    val startX = horizontalPadding + 5.dp.toPx()
    val startY = topPadding + 5.dp.toPx()
    val endY = if (note.pitchBend > 0) startY - pbLineLen else startY + pbLineLen
    drawLine(
      color = secondaryColor,
      start = Offset(startX, startY),
      end = Offset(startX, endY),
      strokeWidth = 2.dp.toPx(),
    )
    val arrowHeadSize = 3.dp.toPx()
    val direction = if (note.pitchBend > 0) 1 else -1
    drawLine(
      color = secondaryColor,
      start = Offset(startX, endY),
      end = Offset(startX - arrowHeadSize, endY + direction * arrowHeadSize),
      strokeWidth = 2.dp.toPx(),
    )
  }
}

private fun DrawScope.drawRegisterLabel(
  note: ShakuhachiNoteWithRegister,
  notation: ShakuhachiNotation,
  secondaryColor: Color,
  textMeasurer: TextMeasurer,
  fontFamily: FontFamily,
) {
  val regLabel = notation.getRegisterLabel(note.register)
  val textLayoutResult =
    textMeasurer.measure(
      regLabel,
      style = TextStyle(fontSize = 9.sp, color = secondaryColor, fontFamily = fontFamily),
    )
  if (notation.registerGlyphSet() == RegisterGlyphSet.CHIKUHO_DOTS || notation.registerGlyphSet() == RegisterGlyphSet.MYOAN_DOTS) {
    val centerX = size.width / 2
    val centerY = 3.dp.toPx()
    val radius = 1.5.dp.toPx()
    when (note.register) {
      ShakuhachiRegister.OTSU -> Unit
      ShakuhachiRegister.KAN -> drawCircle(secondaryColor, radius, Offset(centerX, centerY))
      ShakuhachiRegister.DAI_KAN -> {
        drawCircle(secondaryColor, radius, Offset(centerX - 2.5.dp.toPx(), centerY))
        drawCircle(secondaryColor, radius, Offset(centerX + 2.5.dp.toPx(), centerY))
      }
    }
    return
  }
  val topLeft =
    if (notation.registerGlyphSet() == RegisterGlyphSet.TOZAN_DOTS) {
      Offset((size.width - textLayoutResult.size.width) / 2 - 10.dp.toPx(), 0.dp.toPx())
    } else {
      Offset(size.width - 12.dp.toPx(), 0.dp.toPx())
    }
  drawText(textLayoutResult, topLeft = topLeft)
}

private fun DrawScope.drawRepeat(
  textColor: Color,
  textMeasurer: TextMeasurer,
  fontFamily: FontFamily,
) {
  val textLayoutResult =
    textMeasurer.measure(
      ">",
      style =
        TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = textColor, fontFamily = fontFamily),
    )
  drawText(
    textLayoutResult,
    topLeft = Offset((size.width - textLayoutResult.size.width) / 2, 4.dp.toPx()),
  )
}

private fun DrawScope.drawBreathPause(
  textColor: Color,
  textMeasurer: TextMeasurer,
  fontFamily: FontFamily,
) {
  val textLayoutResult = textMeasurer.measure("△", style = TextStyle(fontSize = 14.sp, color = textColor, fontFamily = fontFamily))
  drawText(
    textLayoutResult,
    topLeft = Offset((size.width - textLayoutResult.size.width) / 2, 4.dp.toPx()),
  )
}

private fun DrawScope.drawPause(textColor: Color) {
  drawCircle(
    color = textColor,
    radius = 8.dp.toPx(),
    center = Offset(size.width / 2, 8.dp.toPx() + 8.dp.toPx()),
    style = Stroke(width = 1.dp.toPx()),
  )
}

private fun DrawScope.drawMainNote(
  note: ShakuhachiNoteWithRegister,
  textColor: Color,
  notation: ShakuhachiNotation,
  textMeasurer: TextMeasurer,
  fontFamily: FontFamily,
) {
  val glyph = notation.getNoteGlyph(note.note)

  val glyphLayoutResult =
    textMeasurer.measure(
      glyph,
      style =
        TextStyle(
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold,
          color = textColor,
          fontFamily = fontFamily,
        ),
    )

  drawText(
    glyphLayoutResult,
    topLeft =
      Offset(
        (size.width - glyphLayoutResult.size.width) / 2,
        if (notation.registerGlyphSet() == RegisterGlyphSet.CHIKUHO_DOTS ||
          notation.registerGlyphSet() == RegisterGlyphSet.MYOAN_DOTS
        ) {
          12.dp.toPx()
        } else {
          4.dp.toPx()
        },
      ),
  )
}

private fun DrawScope.drawMeri(
  note: ShakuhachiNoteWithRegister?,
  onSurfaceColor: Color,
  notation: ShakuhachiNotation,
  textMeasurer: TextMeasurer,
  fontFamily: FontFamily,
) {
  if (note != null) {
    val meriMark = notation.getMeriSymbol(note.note)

    if (meriMark.isNotEmpty()) {
      val meriMarkLayoutResult =
        textMeasurer.measure(
          meriMark,
          style =
            TextStyle(
              fontSize = 10.sp,
              color = onSurfaceColor.copy(alpha = 0.7f),
              fontFamily = fontFamily,
            ),
        )
      val x =
        if (notation.noteGlyphSet() == NoteGlyphSet.TOZAN_KANA || notation.noteGlyphSet().isMyoan()) {
          size.width - meriMarkLayoutResult.size.width - 2.dp.toPx()
        } else {
          2.dp.toPx()
        }
      drawText(
        meriMarkLayoutResult,
        topLeft = Offset(x, 4.dp.toPx() + 10.dp.toPx()),
      )
    }
    if (note.kari && notation.noteGlyphSet() == NoteGlyphSet.TOZAN_KANA) {
      val kariLayoutResult =
        textMeasurer.measure(
          "カ",
          style = TextStyle(fontSize = 10.sp, color = onSurfaceColor.copy(alpha = 0.7f), fontFamily = fontFamily),
        )
      drawText(
        kariLayoutResult,
        topLeft = Offset(size.width - kariLayoutResult.size.width - 2.dp.toPx(), 4.dp.toPx() + 20.dp.toPx()),
      )
    }
  }
}

private fun DrawScope.drawTozanOrnaments(
  note: ShakuhachiNoteWithRegister?,
  notation: ShakuhachiNotation,
  type: CardType,
  color: Color,
  textMeasurer: TextMeasurer,
  fontFamily: FontFamily,
) {
  val tozan = notation.noteGlyphSet() == NoteGlyphSet.TOZAN_KANA
  val chikuho = notation.noteGlyphSet() == NoteGlyphSet.FUHOU_KANA
  val myoan = notation.noteGlyphSet().isMyoan()
  if ((!tozan && !chikuho && !myoan) || note == null) return
  if (type == CardType.NOTE && note.nayashi) {
    val path =
      Path().apply {
        moveTo(size.width / 2 - 5.dp.toPx(), 8.dp.toPx())
        quadraticTo(size.width / 2, 15.dp.toPx(), size.width / 2 + 5.dp.toPx(), 8.dp.toPx())
      }
    drawPath(path, color, style = Stroke(width = 1.dp.toPx()))
  }
  if (tozan && (type == CardType.NOTE || type == CardType.DURATION) && (note.yuri || note.dynamicSwell)) {
    val x = size.width - 3.dp.toPx()
    val path =
      Path().apply {
        moveTo(x, 0f)
        for (segment in 1..12) {
          val offset = if (segment % 2 == 0) -2.dp.toPx() else 2.dp.toPx()
          lineTo(x + offset, size.height * segment / 12)
        }
      }
    drawPath(path, color, style = Stroke(width = 1.dp.toPx()))
  }
  if ((tozan || myoan) && type == CardType.NOTE && note.oshimeri) {
    val x = size.width - 5.dp.toPx()
    val top = 8.dp.toPx()
    val bottom = 16.dp.toPx()
    val path =
      Path().apply {
        moveTo(x, top)
        lineTo(x, bottom)
        moveTo(x - 3.dp.toPx(), bottom - 3.dp.toPx())
        lineTo(x, bottom)
        lineTo(x + 3.dp.toPx(), bottom - 3.dp.toPx())
      }
    drawPath(path, color, style = Stroke(width = 1.dp.toPx()))
  }
  if (chikuho && type == CardType.NOTE && note.shading) {
    val layout = textMeasurer.measure("◓", style = TextStyle(fontSize = 9.sp, color = color, fontFamily = fontFamily))
    drawText(layout, topLeft = Offset(size.width - layout.size.width - 2.dp.toPx(), size.height - layout.size.height))
  }
  if (chikuho && (type == CardType.NOTE || type == CardType.DURATION) && (note.karakara || note.korokoro)) {
    val label =
      when {
        note.karakara && note.korokoro -> "カ\nラ\nカ\nラ\nコ\nロ\nコ\nロ"
        note.karakara -> "カ\nラ\nカ\nラ"
        else -> "コ\nロ\nコ\nロ"
      }
    val layout =
      textMeasurer.measure(
        label,
        style =
          TextStyle(
            fontSize = 7.sp,
            lineHeight = 7.sp,
            color = color,
            fontFamily = fontFamily,
          ),
      )
    drawText(layout, topLeft = Offset(size.width - layout.size.width - 2.dp.toPx(), (size.height - layout.size.height) / 2))
  }
  if (myoan && type == CardType.NOTE && (note.tamane || note.koro || note.muraIki)) {
    val label =
      buildString {
        if (note.tamane) append("タ\nマ\nネ")
        if (note.koro) append("コ\nロ")
        if (note.muraIki) append("ム\nラ\nイ\nキ")
      }
    val layout =
      textMeasurer.measure(
        label,
        style =
          TextStyle(
            fontSize = 7.sp,
            lineHeight = 7.sp,
            color = color,
            fontFamily = fontFamily,
          ),
      )
    drawText(layout, topLeft = Offset(size.width - layout.size.width - 2.dp.toPx(), (size.height - layout.size.height) / 2))
  }
}

private fun DrawScope.drawStrongAttackIndicator(
  color: Color,
  usePointer: Boolean,
) {
  val x = 2.dp.toPx()
  val y = 2.dp.toPx()
  val size = 8.dp.toPx()
  if (usePointer) {
    val path =
      Path().apply {
        moveTo(x, y)
        lineTo(x + size, y + size / 2)
        lineTo(x, y + size)
      }
    drawPath(path, color, style = Stroke(width = 2.dp.toPx()))
  } else {
    val trianglePath =
      Path().apply {
        moveTo(x, y)
        lineTo(x + size, y)
        lineTo(x + size / 2, y + size)
        close()
      }
    drawPath(trianglePath, color, style = Fill)
  }
}
