package com.shaku.hero.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shaku.hero.data.notation.DotSide
import com.shaku.hero.data.notation.DurationMarkup
import com.shaku.hero.data.notation.ShakuhachiNotation
import com.shaku.hero.data.notation.TickType
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.abs

/**
 * Individual note card with hole states
 */
enum class CardType {
  NOTE,
  DURATION,
  PAUSE,
}

/**
 * Note column card for right-to-left hero mode.
 */
@Composable
fun noteColumnCard(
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
  onClick: () -> Unit = {},
  showPillBackground: Boolean = false,
  matchProgress: Float = 0f,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colors
  val primaryColor = colors.primary
  val secondaryColor = colors.secondary
  val onSurfaceColor = colors.onSurface

  Box(
    modifier =
      modifier
        .width(if (showPillBackground) 60.dp else 40.dp)
        .clickable { onClick() },
  ) {
    if (showPillBackground) {
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(30.dp))
            .background(onSurfaceColor.copy(alpha = 0.05f)),
      ) {
        // Match progress fill - Fill background with color based on matching duration
        if (matchProgress > 0f) {
          val displayProgress = if (matchProgress >= 0.9f) 1f else matchProgress
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .fillMaxHeight(displayProgress)
                .align(Alignment.TopCenter)
                .background(primaryColor.copy(alpha = 0.2f)),
          )
        }
      }
    }

    // Progress backgrounds - Top to Bottom (Legacy Kinko style)
    if (!showPillBackground) {
      Canvas(modifier = Modifier.fillMaxSize()) {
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
    }

    // Debug duration in beats
    Text(
      text = "$duration",
      fontSize = 8.sp,
      modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp).alpha(0.4f),
    )

    // Ticks (Chikuho) and Duration lines (Kinko)
    val indicatorColor =
      when {
        isCurrent && type == CardType.DURATION -> primaryColor
        isPlayed -> onSurfaceColor.copy(alpha = 0.3f)
        else -> onSurfaceColor.copy(alpha = 0.75f)
      }

    Canvas(modifier = Modifier.fillMaxSize()) {
      // Ticks
      markup.ticks.forEach { tick ->
        val tickWidth = 8.dp.toPx()
        val tickThickness = 2.dp.toPx()
        val x = size.width // Right side in LTR, but we are in RTL box
        val y = size.height * tick.yOffsetFraction

        if (tick.type == TickType.HORIZONTAL) {
          drawLine(
            color = indicatorColor,
            start = Offset(x, y),
            end = Offset(x - tickWidth, y),
            strokeWidth = tickThickness,
          )
        } else if (tick.type == TickType.VERTICAL) {
          drawLine(
            color = indicatorColor,
            start = Offset(x, y),
            end = Offset(x, y + tickWidth),
            strokeWidth = tickThickness,
          )
        }
      }

      // Kinko duration lines
      if (markup.lineCount > 0 || markup.isTremolo || (note?.tremolo ?: 0f > 0f)) {
        val centerX = size.width / 2
        if (markup.isTremolo || (note?.tremolo ?: 0f > 0f)) {
          val path =
            Path().apply {
              moveTo(centerX, 0f)
              val segments = 12
              val dy = size.height / segments
              for (i in 1..segments) {
                val offsetX = if (i % 2 == 1) 3f else -3f
                lineTo(centerX + offsetX, i * dy)
              }
            }
          drawPath(path, indicatorColor, style = Stroke(width = if (type == CardType.DURATION) 2f else 1f))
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

    // Side dots and Pitch bend
    if (markup.dots.isNotEmpty() || (note != null && abs(note.pitchBend) > 0.1f)) {
      val dotsLeft = markup.dots.filter { it.side == DotSide.LEFT }
      val dotsRight = markup.dots.filter { it.side == DotSide.RIGHT }

      // Draw left dots
      if (dotsLeft.isNotEmpty()) {
        Column(
          modifier = Modifier.align(Alignment.TopEnd).padding(horizontal = 2.dp).padding(top = 24.dp),
          verticalArrangement = Arrangement.spacedBy((-2).dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          dotsLeft.forEach { dot ->
            Text(
              dot.symbol,
              fontSize = if (type == CardType.PAUSE) 7.sp else 14.sp,
              color = secondaryColor,
              lineHeight = if (type == CardType.PAUSE) 7.sp else 10.sp,
            )
          }
        }
      }

      // Draw right dots and Pitch bend
      Column(
        modifier = Modifier.align(Alignment.TopStart).padding(horizontal = 2.dp).padding(top = 24.dp),
        verticalArrangement = Arrangement.spacedBy((-2).dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        // Pitch bend indicator just over the dots
        if (note != null && abs(note.pitchBend) > 0.1f) {
          Canvas(modifier = Modifier.size(10.dp).padding(bottom = 2.dp)) {
            val pbLineLen = 6.dp.toPx()
            val startX = size.width / 2
            val startY = size.height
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

        dotsRight.forEach { dot ->
          Text(
            dot.symbol,
            fontSize = if (type == CardType.PAUSE) 7.sp else 14.sp,
            color = secondaryColor,
            lineHeight = if (type == CardType.PAUSE) 7.sp else 10.sp,
          )
        }
      }
    }

    // Register label - top-right of the card
    if (showRegister && note != null) {
      val regLabel = notation.getRegisterLabel(note.register)
      Text(
        regLabel,
        fontSize = 9.sp,
        color = secondaryColor,
        modifier =
          Modifier
            .align(Alignment.TopStart) // In RTL, Start is Right
            .padding(start = 2.dp, top = 2.dp),
      )
    }

    // Main note text
    if (isRepeat) {
      Text(
        ">",
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        color =
          when {
            isCurrent -> primaryColor
            isPlayed -> onSurfaceColor.copy(alpha = 0.3f)
            else -> onSurfaceColor.copy(alpha = 0.85f)
          },
        modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp),
      )
    } else if (type == CardType.PAUSE) {
      if (markup.showPauseCircle) {
        Canvas(
          modifier =
            Modifier
              .size(16.dp)
              .align(Alignment.TopCenter)
              .padding(top = 8.dp),
        ) {
          drawCircle(
            color =
              when {
                isCurrent -> primaryColor
                isPlayed -> onSurfaceColor.copy(alpha = 0.3f)
                else -> onSurfaceColor.copy(alpha = 0.85f)
              },
            radius = size.width / 2,
            style = Stroke(width = 1.dp.toPx()),
          )
        }
      }
    } else if (note != null) {
      Box(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
      ) {
        val glyph = notation.getNoteGlyph(note.note)
        val meriMark = notation.getMeriSymbol(note.note)

        Text(
          glyph,
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold,
          color =
            when {
              isCurrent -> primaryColor
              isPlayed -> onSurfaceColor.copy(alpha = 0.3f)
              else -> onSurfaceColor.copy(alpha = 0.85f)
            },
          modifier = Modifier.align(Alignment.TopCenter),
        )
        if (meriMark.isNotEmpty()) {
          Text(
            meriMark,
            fontSize = 10.sp,
            color = onSurfaceColor.copy(alpha = 0.7f),
            modifier =
              Modifier
                .align(Alignment.TopCenter)
                .padding(start = 14.dp, top = 10.dp),
          )
        }
      }
    }
  }
}
