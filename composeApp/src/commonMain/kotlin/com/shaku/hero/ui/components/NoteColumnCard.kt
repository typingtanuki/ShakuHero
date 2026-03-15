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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shaku.hero.data.CardStyle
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
  dotPosition: String?,
  dotCount: Int? = null,
  onClick: () -> Unit = {},
  showPillBackground: Boolean = false,
  matchProgress: Float = 0f,
  cardStyle: CardStyle = CardStyle.KANA,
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

    // Kinko duration lines
    if (type == CardType.NOTE || type == CardType.DURATION) {
      val lineColor =
        when {
          isCurrent && type == CardType.DURATION -> primaryColor
          isPlayed -> onSurfaceColor.copy(alpha = 0.3f)
          else -> onSurfaceColor.copy(alpha = 0.75f)
        }
      Canvas(modifier = Modifier.fillMaxSize()) {
        val centerX = size.width / 2
        if (type == CardType.DURATION || duration == 2) {
          if (note?.tremolo ?: 0f > 0f) {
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
            drawPath(path, lineColor, style = Stroke(width = if (type == CardType.DURATION) 2f else 1f))
          } else {
            drawLine(
              color = lineColor,
              start = Offset(centerX, 0f),
              end = Offset(centerX, size.height),
              strokeWidth = if (type == CardType.DURATION) 2f else 1f,
            )
          }
        } else if (duration == 1) {
          drawLine(
            color = lineColor,
            start = Offset(centerX - 2f, 0f),
            end = Offset(centerX - 2f, size.height),
            strokeWidth = 1f,
          )
          drawLine(
            color = lineColor,
            start = Offset(centerX + 2f, 0f),
            end = Offset(centerX + 2f, size.height),
            strokeWidth = 1f,
          )
        }
      }
    }

    // Side dots and Pitch bend
    if ((dotPosition != null && dotCount != null && dotCount > 0) || (note != null && abs(note.pitchBend) > 0.1f)) {
      // In RTL, Start is Right (Kinko traditional) and End is Left
      val alignment = if (dotPosition == "right") Alignment.TopStart else Alignment.TopEnd
      val symbol = if (type == CardType.PAUSE) "▲" else "•"

      Column(
        modifier = Modifier.align(alignment).padding(horizontal = 2.dp).padding(top = 24.dp),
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

        if (dotCount != null) {
          for (i in 0 until dotCount) {
            Text(
              symbol,
              fontSize = if (type == CardType.PAUSE) 7.sp else 14.sp,
              color = secondaryColor,
              lineHeight = if (type == CardType.PAUSE) 7.sp else 10.sp,
            )
          }
        }
      }
    }

    // Register label - top-right of the card
    if (showRegister && note != null) {
      val regLabel =
        when (cardStyle) {
          CardStyle.KANA -> note.register.label
          CardStyle.ENGLISH -> note.register.englishLabel
          CardStyle.NUMBER -> note.register.englishLabel
        }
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
    val label = if (note != null) note.note.label else ""
    val mainChar = label.firstOrNull()?.toString() ?: ""
    val meriMark = if (label.length > 1) label.substring(1) else ""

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
    } else {
      Box(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
      ) {
        when (cardStyle) {
          CardStyle.KANA -> {
            Text(
              mainChar,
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
                if (meriMark.contains("大")) "大" else "メ",
                fontSize = 10.sp,
                color = onSurfaceColor.copy(alpha = 0.7f),
                modifier =
                  Modifier
                    .align(Alignment.TopCenter)
                    .padding(start = 14.dp, top = 10.dp),
              )
            }
          }
          CardStyle.ENGLISH -> {
            val englishLabel = note?.note?.englishLabel ?: ""
            val baseNote = englishLabel.take(2)
            val mark = englishLabel.drop(2)

            Text(
              baseNote,
              fontSize = 16.sp,
              fontWeight = FontWeight.Bold,
              color =
                when {
                  isCurrent -> primaryColor
                  isPlayed -> onSurfaceColor.copy(alpha = 0.3f)
                  else -> onSurfaceColor.copy(alpha = 0.85f)
                },
              modifier = Modifier.align(Alignment.TopCenter),
            )
            if (mark.isNotEmpty()) {
              Text(
                mark,
                fontSize = 10.sp,
                color = onSurfaceColor.copy(alpha = 0.7f),
                modifier =
                  Modifier
                    .align(Alignment.TopCenter)
                    .padding(start = 16.dp, top = 10.dp),
              )
            }
          }
          CardStyle.NUMBER -> {
            Text(
              note?.note?.holeCount?.toString() ?: "",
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
            if (note?.note?.isMeri() == true) {
              Text(
                if (note.note.isDaiMeri()) "d" else "m",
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
  }
}
