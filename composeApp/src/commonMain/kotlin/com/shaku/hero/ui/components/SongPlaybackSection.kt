package com.shaku.hero.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.LocalContentColor
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.shaku.hero.viewmodel.HeroUiState
import com.shaku.hero.viewmodel.NotationStyle

/**
 * Song playback section - horizontal note list
 */
@Composable
fun songPlaybackSection(
  uiState: HeroUiState,
  onBackToSelection: () -> Unit,
  onPlayPause: () -> Unit,
  onStop: () -> Unit,
  onToggleMicrophone: () -> Unit,
  onNoteClick: (Int) -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth(),
  ) {
    // Header with back button, song info, and play/pause/stop buttons
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(8.dp),
    ) {
      IconButton(onClick = onBackToSelection) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to selection")
      }

      Spacer(modifier = Modifier.width(8.dp))

      Text(
        "${uiState.currentNoteIndex + 1}/${uiState.songNotes.size} notes",
        style = MaterialTheme.typography.caption,
        color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f),
      )

      Spacer(modifier = Modifier.weight(1f))

      Row(
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Microphone toggle button with visual feedback when active
        IconButton(onClick = onToggleMicrophone) {
          Icon(
            if (uiState.isMicrophoneEnabled) Icons.Default.Mic else Icons.Default.MicOff,
            contentDescription = "Toggle microphone",
            tint = if (uiState.isMicrophoneEnabled && uiState.isListening) MaterialTheme.colors.primary else LocalContentColor.current,
          )
        }
        Spacer(modifier = Modifier.width(8.dp))

        // Play/Pause button - show correct icon based on playing state
        IconButton(onClick = onPlayPause) {
          Icon(
            if (uiState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
            contentDescription = if (uiState.isPlaying) "Pause" else "Play",
          )
        }
        Spacer(modifier = Modifier.width(8.dp))

        // Stop button
        IconButton(onClick = onStop) {
          Icon(Icons.Default.Stop, contentDescription = "Stop")
        }
      }
    }

    // Horizontal note list and target fingering charts
    Row(
      modifier =
        Modifier
          .weight(1f)
          .fillMaxWidth(),
    ) {
      Box(
        modifier = Modifier.weight(1f),
      ) {
        if (uiState.notationStyle == NotationStyle.KINKO) {
          noteColumnsRightToLeft(
            uiState = uiState,
            onNoteClick = onNoteClick,
          )
        } else {
          WesternNoteSheet(
            uiState = uiState,
            onNoteClick = onNoteClick,
          )
        }
      }

      // Fingering chart column for target and next notes
      val targetNoteIndex = if (uiState.isListening) uiState.playAlongNoteIndex else uiState.playbackNoteIndex
      val targetNote = uiState.songNotes.getOrNull(targetNoteIndex)?.note
      val nextNote = uiState.songNotes.getOrNull(targetNoteIndex + 1)?.note

      Row(
        modifier = Modifier.padding(horizontal = 8.dp).padding(vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (targetNote != null) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            FingeringChart(note = targetNote)
            Text(
              targetNote.label,
              style = MaterialTheme.typography.caption,
              color = MaterialTheme.colors.primary,
            )
          }
        }
        if (nextNote != null) {
          Column(
            modifier = Modifier.alpha(0.4f),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            FingeringChart(note = nextNote)
            Text(
              nextNote.label,
              style = MaterialTheme.typography.caption,
              color = MaterialTheme.colors.onSurface,
            )
          }
        }
      }
    }

    // Pitch detection feedback at the bottom of the note list area
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(16.dp),
    ) {
      if (uiState.isListening) {
        uiState.lastDetectedPitch?.let { (noteName, frequency) ->
          Text("Detected: $noteName (${frequency.toInt()} Hz)", style = MaterialTheme.typography.body1)
        } ?: run {
          Text("Listening for pitch...", style = MaterialTheme.typography.body2)
        }
      } else {
        Text("Microphone is OFF", style = MaterialTheme.typography.body2)
      }

      Spacer(modifier = Modifier.height(8.dp))

      val progress =
        when {
          !uiState.isListening -> 0.0f
          uiState.pitchProximity == 0.0f -> null
          else -> uiState.pitchProximity
        }

      // Pitch proximity indicator
      if (progress == null) {
        CircularProgressIndicator(
          modifier = Modifier.size(60.dp),
          strokeWidth = 6.dp,
        )
      } else {
        CircularProgressIndicator(
          progress = progress,
          modifier = Modifier.size(60.dp),
          color =
            when {
              !uiState.isListening -> Color.Black
              uiState.pitchProximity > 0.8f -> Color.Green
              uiState.pitchProximity > 0.5f -> Color.Yellow
              else -> Color.Red
            },
          strokeWidth = 6.dp,
        )
      }

      Spacer(modifier = Modifier.height(4.dp))

      Text(
        when {
          !uiState.isListening -> "Off"
          uiState.pitchProximity > 0.8f -> "Perfect!"
          uiState.pitchProximity > 0.5f -> "Close"
          else -> "Try again"
        },
        style = MaterialTheme.typography.caption,
      )
    }
  }
}
