package com.shaku.hero.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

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
  modifier: Modifier = Modifier,
) {
  val playbackColor = Color(0x202196F3)
  val playAlongColor = Color(0x204CAF50)

  Box(
    modifier =
      modifier
        .width(40.dp)
        .clickable { onClick() },
  ) {
    // Progress backgrounds - Top to Bottom
    Canvas(modifier = Modifier.fillMaxSize()) {
      if (playbackProgress > 0f) {
        drawRect(
          color = playbackColor,
          topLeft = Offset(0f, 0f),
          size = Size(size.width / 2, size.height * playbackProgress),
        )
      }
      if (playAlongProgress > 0f) {
        drawRect(
          color = playAlongColor,
          topLeft = Offset(size.width / 2, 0f),
          size = Size(size.width / 2, size.height * playAlongProgress),
        )
      }
    }

    // Kinko duration lines
    if (type == CardType.NOTE || type == CardType.DURATION) {
      val lineColor =
        when {
          isCurrent && type == CardType.DURATION -> MaterialTheme.colors.primary
          isPlayed -> MaterialTheme.colors.onSurface.copy(alpha = 0.3f)
          else -> MaterialTheme.colors.onSurface.copy(alpha = 0.75f)
        }
      Canvas(modifier = Modifier.fillMaxSize()) {
        val centerX = size.width / 2
        if (type == CardType.DURATION || duration == 2) {
          drawLine(
            color = lineColor,
            start = Offset(centerX, 0f),
            end = Offset(centerX, size.height),
            strokeWidth = if (type == CardType.DURATION) 2f else 1f,
          )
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

    // Side dots/triangles for quarter note durations or longer
    if (dotPosition != null && dotCount != null && dotCount > 0) {
      // In RTL, Start is Right and End is Left
      val alignment = if (dotPosition == "right") Alignment.CenterStart else Alignment.CenterEnd
      val symbol = if (type == CardType.PAUSE) "▲" else "•"
      Column(
        modifier = Modifier.align(alignment).padding(horizontal = 2.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        repeat(dotCount) {
          Text(
            symbol,
            fontSize = if (type == CardType.PAUSE) 7.sp else 14.sp,
            color = MaterialTheme.colors.secondary,
            lineHeight = if (type == CardType.PAUSE) 7.sp else 10.sp,
          )
        }
      }
    }

    // Register label
    if (showRegister && note != null) {
      Text(
        note.register.label,
        fontSize = 9.sp,
        color = MaterialTheme.colors.secondary,
        modifier =
          Modifier
            .align(Alignment.TopEnd)
            .padding(end = 1.dp, top = 1.dp),
      )
    }

    // Main note text
    val label =
      if (note != null) {
        note.note.label
      } else if (type == CardType.DURATION) {
        ""
      } else if (type == CardType.PAUSE) {
        "O"
      } else {
        ""
      }
    val mainChar = label.firstOrNull()?.toString() ?: ""
    val extraChars = if (label.length > 1) label.substring(1) else ""

    if (isRepeat) {
      Text(
        ">",
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        color =
          when {
            isCurrent -> MaterialTheme.colors.primary
            isPlayed -> MaterialTheme.colors.onSurface.copy(alpha = 0.3f)
            else -> MaterialTheme.colors.onSurface.copy(alpha = 0.85f)
          },
        modifier = Modifier.align(Alignment.Center),
      )
    } else {
      Text(
        mainChar,
        fontSize = if (type == CardType.PAUSE) 14.sp else 18.sp,
        fontWeight = FontWeight.Bold,
        color =
          when {
            isCurrent -> MaterialTheme.colors.primary
            isPlayed -> MaterialTheme.colors.onSurface.copy(alpha = 0.3f)
            else -> MaterialTheme.colors.onSurface.copy(alpha = 0.85f)
          },
        modifier = Modifier.align(Alignment.Center),
      )
      if (extraChars.isNotEmpty()) {
        Text(
          extraChars,
          fontSize = 10.sp,
          color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f),
          modifier =
            Modifier
              .align(Alignment.Center)
              .padding(top = 22.dp),
        )
      }
    }
  }
}
