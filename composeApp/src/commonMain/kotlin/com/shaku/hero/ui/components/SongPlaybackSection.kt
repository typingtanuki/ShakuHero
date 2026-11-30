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
import androidx.compose.material.AlertDialog
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.LocalContentColor
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Slider
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.notation.NoteLayout
import com.shaku.hero.data.notation.ShakuhachiNotation

/**
 * Song playback section - horizontal note list
 */
@Composable
fun SongPlaybackSection(
  uiState: SongPlaybackUiState,
  onBackToSelection: () -> Unit,
  onPlayPause: () -> Unit,
  onStop: () -> Unit,
  onToggleMicrophone: () -> Unit,
  onNoteClick: (Int) -> Unit,
  onSetLoopStart: () -> Unit,
  onSetLoopEnd: () -> Unit,
  onClearLoop: () -> Unit,
  showLoopControls: Boolean = true,
  showPerformanceTakeControls: Boolean = true,
  onCopySong: () -> Unit,
  onCopyLosslessSong: () -> Unit,
  onShareSong: () -> Unit,
  onSaveSong: (String) -> Unit,
  onExportMidi: () -> Unit = {},
  onExportNotationImage: (() -> Unit)? = null,
  onClearError: () -> Unit,
  onTogglePerformanceTakeControls: () -> Unit = {},
  settingsContent: @Composable () -> Unit = {},
  toolbarContent: @Composable () -> Unit = {},
  onStartPerformanceTake: () -> Unit = {},
  onStopPerformanceTake: () -> Unit = {},
  onReplayPerformanceTake: () -> Unit = {},
  onDeletePerformanceTake: () -> Unit = {},
  onPerformanceTakeMixChanged: (Float) -> Unit = {},
  onSetLoopStartAt: (Int) -> Unit = {},
  onSetLoopEndAt: (Int) -> Unit = {},
  showMicrophoneControl: Boolean = true,
) {
  var showDeleteTakeDialog by remember { mutableStateOf(false) }
  var showSaveSongDialog by remember(uiState.selectedSong?.id) { mutableStateOf(false) }
  var saveSongTitle by remember(uiState.selectedSong?.id) {
    mutableStateOf(uiState.selectedSong?.title.orEmpty())
  }
  var loopMenuNoteIndex by remember { mutableStateOf<Int?>(null) }
  var showSongActionsMenu by remember(uiState.selectedSong?.id) { mutableStateOf(false) }
  LaunchedEffect(showLoopControls) {
    if (!showLoopControls) loopMenuNoteIndex = null
  }
  Column(
    modifier = Modifier.fillMaxWidth(),
  ) {
    PageHeader(
      title = uiState.selectedSong?.title.orEmpty(),
      onBack = onBackToSelection,
      backDescription = "Back to song selection",
      subtitle = "${uiState.currentNoteIndex + 1}/${uiState.songNotes.size} notes",
      actions = {
        settingsContent()
        Box {
          HoverTooltip("Copy, share, or export song") {
            IconButton(onClick = { showSongActionsMenu = true }) {
              Icon(Icons.Default.MoreVert, contentDescription = "Song actions")
            }
          }
          DropdownMenu(
            expanded = showSongActionsMenu,
            onDismissRequest = { showSongActionsMenu = false },
          ) {
            DropdownMenuItem(
              onClick = {
                showSongActionsMenu = false
                onCopySong()
              },
            ) {
              Icon(Icons.Default.ContentCopy, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Copy notation")
            }
            DropdownMenuItem(
              onClick = {
                showSongActionsMenu = false
                showSaveSongDialog = true
              },
            ) {
              Icon(Icons.Default.Save, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Save song to library")
            }

            DropdownMenuItem(
              onClick = {
                showSongActionsMenu = false
                onShareSong()
              },
            ) {
              Icon(Icons.Default.Share, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Share song")
            }
            DropdownMenuItem(
              onClick = {
                showSongActionsMenu = false
                onExportMidi()
              },
            ) {
              Icon(Icons.Default.FileDownload, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Export MIDI")
            }
            DropdownMenuItem(
              onClick = {
                showSongActionsMenu = false
                onCopyLosslessSong()
              },
            ) {
              Icon(Icons.Default.ContentCopy, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Copy lossless song")
            }
          }
        }
      },
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceEvenly,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      HoverTooltip(if (uiState.shouldShowPauseAction) "Pause playback" else "Start playback") {
        IconButton(onClick = onPlayPause) {
          Icon(
            if (uiState.shouldShowPauseAction) Icons.Default.Pause else Icons.Default.PlayArrow,
            contentDescription = if (uiState.shouldShowPauseAction) "Pause" else "Play",
          )
        }
      }
      HoverTooltip("Stop playback") {
        IconButton(onClick = onStop) {
          Icon(Icons.Default.Stop, contentDescription = "Stop")
        }
      }
      onExportNotationImage?.let { onExport ->
        HoverTooltip("Export notation as an image") {
          IconButton(onClick = onExport) {
            Icon(Icons.Default.Image, contentDescription = "Export notation as image")
          }
        }
      }
      if (showMicrophoneControl && !uiState.isDynamic) {
        HoverTooltip("Toggle microphone pitch matching") {
          IconButton(onClick = onToggleMicrophone) {
            Icon(
              if (uiState.isMicrophoneEnabled) Icons.Default.Mic else Icons.Default.MicOff,
              contentDescription = "Toggle microphone",
              tint = if (uiState.isMicrophoneEnabled && uiState.isListening) MaterialTheme.colors.primary else LocalContentColor.current,
            )
          }
        }
      }
      if (showPerformanceTakeControls && uiState.canTogglePerformanceTakeControls) {
        HoverTooltip("Show or hide performance take controls") {
          TextButton(
            onClick = onTogglePerformanceTakeControls,
            enabled = !uiState.isRecordingTake && !uiState.isSavingPerformanceTake,
          ) {
            Text("Takes: ${if (uiState.showPerformanceTakeControls) "On" else "Off"}")
          }
        }
      }
    }
    toolbarContent()

    if (showPerformanceTakeControls && uiState.showPerformanceTakeControls) {
      Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          TextButton(
            onClick = { if (uiState.isRecordingTake) onStopPerformanceTake() else onStartPerformanceTake() },
            enabled = !uiState.isSavingPerformanceTake,
          ) {
            Text(
              when {
                uiState.isRecordingTake -> "Stop take"
                uiState.isSavingPerformanceTake -> "Saving take…"
                else -> "Record take"
              },
            )
          }
          TextButton(
            onClick = onReplayPerformanceTake,
            enabled = uiState.hasPerformanceTake && !uiState.isPlaying && !uiState.isRecordingTake && !uiState.isSavingPerformanceTake,
          ) {
            Text(if (uiState.isPlayingTake) "Take playing" else "Replay take")
          }
          TextButton(
            onClick = { showDeleteTakeDialog = true },
            enabled = uiState.hasPerformanceTake && !uiState.isPlayingTake && !uiState.isRecordingTake && !uiState.isSavingPerformanceTake,
          ) { Text("Delete take") }
        }
        if (uiState.hasPerformanceTake) {
          Text("Saved take · ${formatTakeDuration(uiState.performanceTakeDurationMs)}")
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Guide", style = MaterialTheme.typography.caption)
            Slider(
              value = uiState.performanceTakeMix,
              onValueChange = onPerformanceTakeMixChanged,
              valueRange = 0f..1f,
              modifier = Modifier.weight(1f),
              enabled = uiState.isPlayingTake,
            )
            Text("Take", style = MaterialTheme.typography.caption)
          }
        }
      }
    }

    if (showLoopControls) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        HoverTooltip("Set the selected note as the loop start") {
          TextButton(onClick = onSetLoopStart, enabled = !uiState.isPlaying) {
            Text("Loop start: ${uiState.loopStartIndex?.plus(1) ?: "—"}")
          }
        }
        HoverTooltip("Set the loop end after the selected start note") {
          TextButton(onClick = onSetLoopEnd, enabled = !uiState.isPlaying && uiState.loopStartIndex != null) {
            Text("Loop end: ${uiState.loopEndIndex?.plus(1) ?: "—"}")
          }
        }
        if (uiState.loopStartIndex != null || uiState.loopEndIndex != null) {
          HoverTooltip("Clear the loop and play the full song") {
            TextButton(onClick = onClearLoop) { Text("Clear") }
          }
        }
      }
    }

    uiState.selectedSong?.practiceTip?.let { practiceTip ->
      Surface(
        color = MaterialTheme.colors.primary.copy(alpha = 0.08f),
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
      ) {
        Text(
          practiceTip,
          style = MaterialTheme.typography.body2,
          modifier = Modifier.padding(12.dp),
        )
      }
    }

    SongNotationDisplay(
      uiState = uiState,
      onNoteClick = onNoteClick,
      onNoteLongClick =
        if (showLoopControls) {
          { loopMenuNoteIndex = it }
        } else {
          null
        },
      modifier = Modifier.weight(1f).fillMaxWidth(),
    )
  }

  if (showDeleteTakeDialog) {
    AlertDialog(
      onDismissRequest = { showDeleteTakeDialog = false },
      title = { Text("Delete recording?") },
      confirmButton = {
        TextButton(onClick = {
          onDeletePerformanceTake()
          showDeleteTakeDialog = false
        }) { Text("Delete") }
      },
      dismissButton = { TextButton(onClick = { showDeleteTakeDialog = false }) { Text("Cancel") } },
    )
  }
  if (showLoopControls) {
    loopMenuNoteIndex?.let { noteIndex ->
      val note = uiState.songNotes.getOrNull(noteIndex)
      if (note != null) {
        val canSelectLoopPoint = !uiState.isPlaying && note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END
        AlertDialog(
          onDismissRequest = { loopMenuNoteIndex = null },
          title = { Text("Set loop point") },
          text = { Text("Choose how note ${noteIndex + 1} marks the loop.") },
          confirmButton = {
            TextButton(
              onClick = {
                onSetLoopStartAt(noteIndex)
                loopMenuNoteIndex = null
              },
              enabled = canSelectLoopPoint,
            ) { Text("Loop start") }
          },
          dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
              TextButton(
                onClick = {
                  onSetLoopEndAt(noteIndex)
                  loopMenuNoteIndex = null
                },
                enabled = canSelectLoopPoint && uiState.loopStartIndex?.let { noteIndex >= it } == true,
              ) { Text("Loop end") }
              TextButton(
                onClick = {
                  onClearLoop()
                  loopMenuNoteIndex = null
                },
                enabled = uiState.loopStartIndex != null || uiState.loopEndIndex != null,
              ) { Text("Clear loop") }
            }
          },
        )
      }
    }
  }

  if (showSaveSongDialog) {
    AlertDialog(
      onDismissRequest = { showSaveSongDialog = false },
      title = { Text("Save song to library") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("This saves the notation to your song library.")
          Text("It does not save the original audio or its separate audio-annotation draft.")
          OutlinedTextField(
            value = saveSongTitle,
            onValueChange = { title -> saveSongTitle = title },
            label = { Text("Song title") },
            singleLine = true,
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            showSaveSongDialog = false
            onSaveSong(saveSongTitle)
          },
          enabled = saveSongTitle.isNotBlank(),
        ) { Text("Save song") }
      },
      dismissButton = {
        TextButton(onClick = { showSaveSongDialog = false }) {
          Text("Cancel")
        }
      },
    )
  }

  if (uiState.errorTitle != null && uiState.errorMessage != null) {
    AlertDialog(
      onDismissRequest = onClearError,
      title = { Text(uiState.errorTitle!!) },
      text = { Text(uiState.errorMessage!!) },
      confirmButton = {
        TextButton(onClick = onClearError) {
          Text("OK")
        }
      },
    )
  }
}

private fun formatTakeDuration(durationMs: Long): String {
  val totalSeconds = durationMs / 1000L
  val minutes = totalSeconds / 60L
  val seconds = totalSeconds % 60L
  return "$minutes:${seconds.toString().padStart(2, '0')}"
}

@Composable
fun SongNotationDisplay(
  uiState: SongPlaybackUiState,
  onNoteClick: ((Int) -> Unit)? = null,
  modifier: Modifier = Modifier,
  onNoteLongClick: ((Int) -> Unit)? = null,
) {
  Row(modifier = modifier) {
    Box(modifier = Modifier.weight(1f)) {
      when (uiState.notation.layout) {
        NoteLayout.DYNAMIC ->
          DynamicNoteColumn(uiState = uiState, onNoteClick = onNoteClick, onNoteLongClick = onNoteLongClick)
        NoteLayout.WESTERN ->
          WesternNoteSheet(uiState = uiState, onNoteClick = onNoteClick, onNoteLongClick = onNoteLongClick)
        NoteLayout.CARD ->
          NoteColumnsRightToLeft(uiState = uiState, onNoteClick = onNoteClick, onNoteLongClick = onNoteLongClick)
      }
    }

    val targetNoteIndex =
      if (uiState.isListening && !uiState.isDynamic) uiState.playAlongNoteIndex else uiState.playbackNoteIndex
    val targetNote = uiState.songNotes.getOrNull(targetNoteIndex)?.note
    val nextNote = uiState.songNotes.getOrNull(targetNoteIndex + 1)?.note
    val notationSettings = ShakuhachiNotation(uiState.notation)

    Column(
      modifier = Modifier.padding(horizontal = 8.dp).padding(vertical = 16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
      ) {
        if (targetNote != null) {
          Column(
            modifier = Modifier.width(60.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            FingeringChart(note = targetNote, notation = notationSettings)
            Text(
              notationSettings.getNoteLabel(targetNote),
              style = MaterialTheme.typography.caption,
              color = MaterialTheme.colors.primary,
            )
          }
        } else {
          Spacer(modifier = Modifier.width(60.dp))
        }

        if (nextNote != null) {
          Column(
            modifier = Modifier.width(60.dp).alpha(0.4f),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            FingeringChart(note = nextNote, notation = notationSettings)
            Text(
              notationSettings.getNoteLabel(nextNote),
              style = MaterialTheme.typography.caption,
              color = MaterialTheme.colors.onSurface,
            )
          }
        } else {
          Spacer(modifier = Modifier.width(60.dp))
        }
      }

      Spacer(modifier = Modifier.height(16.dp))
      PitchDetectionMiniFeedback(uiState, modifier = Modifier.width(128.dp))
    }
  }
}

@Composable
private fun PitchDetectionMiniFeedback(
  uiState: SongPlaybackUiState,
  modifier: Modifier = Modifier,
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = modifier,
  ) {
    if (uiState.isListening) {
      val progress =
        when {
          uiState.pitchProximity == 0.0f -> null
          else -> uiState.pitchProximity
        }

      Box(contentAlignment = Alignment.Center) {
        if (progress == null) {
          CircularProgressIndicator(
            modifier = Modifier.size(32.dp),
            strokeWidth = 3.dp,
          )
        } else {
          CircularProgressIndicator(
            progress = progress,
            modifier = Modifier.size(32.dp),
            color =
              when {
                uiState.pitchProximity > 0.8f -> Color.Green
                uiState.pitchProximity > 0.5f -> Color.Yellow
                else -> Color.Red
              },
            strokeWidth = 3.dp,
          )
        }

        uiState.lastDetectedPitch?.let { pitch ->
          Text(
            pitch.first,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
          )
        }
      }

      Text(
        when {
          uiState.pitchProximity > 0.8f -> "OK"
          uiState.pitchProximity > 0.5f -> "..."
          else -> "!!"
        },
        style = MaterialTheme.typography.overline,
        fontSize = 8.sp,
      )
    } else {
      Icon(
        Icons.Default.MicOff,
        contentDescription = null,
        modifier = Modifier.size(16.dp),
        tint = MaterialTheme.colors.onSurface.copy(alpha = 0.3f),
      )
    }
  }
}
