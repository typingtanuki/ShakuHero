package com.shaku.hero.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Button
import androidx.compose.material.Checkbox
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Slider
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.shaku.hero.audio.SpectrogramData
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import com.shaku.hero.ui.components.HeroDropdown
import com.shaku.hero.ui.components.PageHeader
import com.shaku.hero.ui.toClipEntry
import com.shaku.hero.viewmodel.ANNOTATION_BPM
import com.shaku.hero.viewmodel.ANNOTATION_TIMELINE_ROW_DURATION_MS
import com.shaku.hero.viewmodel.AnnotationReportFormatter
import com.shaku.hero.viewmodel.AnnotationUiState
import com.shaku.hero.viewmodel.AnnotationViewModel
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val noteColors =
  listOf(
    Color(0xFF5E81AC),
    Color(0xFF88C0D0),
    Color(0xFFA3BE8C),
    Color(0xFFEBCB8B),
    Color(0xFFD08770),
    Color(0xFFB48EAD),
    Color(0xFF8FBCBB),
    Color(0xFFD8DEE9),
  )

@Composable
fun AnnotationScreen(
  onBack: () -> Unit,
  viewModel: AnnotationViewModel = koinViewModel(),
) {
  val state by viewModel.uiState.collectAsState()
  var editingNoteIndex by remember { mutableStateOf<Int?>(null) }
  var showReport by remember { mutableStateOf(false) }
  val clipboard = LocalClipboard.current
  val coroutineScope = rememberCoroutineScope()
  DisposableEffect(viewModel) {
    viewModel.onScreenEntered()
    onDispose { viewModel.onScreenExited() }
  }
  Column(modifier = Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    PageHeader(
      title = "GOT audio annotation",
      onBack = onBack,
      backDescription = "Back to Tools",
      actions = {
        TextButton(onClick = { showReport = true }, enabled = state.notes.isNotEmpty()) { Text("Text report") }
      },
    )
    val rowCount =
      if (state.spectrogram != null) {
        ceil(state.durationMs.toDouble() / ANNOTATION_TIMELINE_ROW_DURATION_MS).toInt()
      } else {
        0
      }
    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      item {
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (state.songs.isNotEmpty()) {
            HeroDropdown(
              label = "GOT recording",
              options = state.songs,
              selected = state.selectedSong ?: state.songs.first(),
              onSelected = viewModel::selectSong,
              optionToText = { song -> song.title },
            )
          } else {
            Text("No GOT recordings are available in this build.")
          }
          if (state.spectrogram != null) {
            HeroDropdown(
              label = "Shakuhachi length",
              options = ShakuhachiPitchDatabase.getAllLengths(),
              selected = state.pendingShakuhachiLength ?: state.shakuhachiLength,
              onSelected = viewModel::setShakuhachiLength,
              optionToText = { length -> "${length.value} shaku" },
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
              onClick = viewModel::togglePlayback,
              enabled = state.isAudioAvailable && !state.isPreparing,
            ) {
              Text(if (state.isPlaying) "Pause" else "Play")
            }
            Button(onClick = viewModel::stopPlayback, enabled = state.playbackPositionMs > 0L || state.isPlaying) {
              Text("Stop")
            }
            Row {
              Checkbox(
                checked = state.isGeneratedAudioEnabled,
                onCheckedChange = viewModel::setGeneratedAudioEnabled,
              )
              Text("Play generated notes in sync", modifier = Modifier.padding(top = 12.dp))
            }
            Button(
              onClick = { viewModel.setAddingBoundary(!state.isAddingBoundary) },
              enabled = state.notes.isNotEmpty() && !state.isTranscriptionPreparing,
            ) {
              Text(if (state.isAddingBoundary) "Tap timeline…" else "Add boundary")
            }
          }
          Text(state.status, style = MaterialTheme.typography.caption)
          if (state.durationMs > 0L) {
            Text(
              "Tap a note to edit its register and pitch. Delete a note to extend the previous event; use Add boundary to split or tap a boundary to merge.",
              style = MaterialTheme.typography.caption,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(formatTime(state.playbackPositionMs))
              Slider(
                value = state.playbackPositionMs.toFloat().coerceIn(0f, state.durationMs.toFloat()),
                onValueChange = { viewModel.seekTo(it.toLong()) },
                valueRange = 0f..state.durationMs.toFloat(),
                enabled = state.isAudioAvailable && !state.isPreparing,
                modifier = Modifier.weight(1f),
              )
              Text(formatTime(state.durationMs))
            }
          }
          val spectrogram = state.spectrogram
          if (spectrogram == null) {
            if (state.isSpectrogramPreparing) {
              Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text("Generating audio spectrogram", style = MaterialTheme.typography.caption)
                  Text("${(state.spectrogramGenerationProgress * 100f).roundToInt()}%", style = MaterialTheme.typography.caption)
                }
                LinearProgressIndicator(
                  progress = state.spectrogramGenerationProgress,
                  modifier = Modifier.fillMaxWidth(),
                )
              }
            }
          } else {
            if (state.isSoundModelPreparing) {
              Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text("Generating sound-model spectrograms", style = MaterialTheme.typography.caption)
                  Text("${(state.soundModelGenerationProgress * 100f).roundToInt()}%", style = MaterialTheme.typography.caption)
                }
                LinearProgressIndicator(
                  progress = state.soundModelGenerationProgress,
                  modifier = Modifier.fillMaxWidth(),
                )
              }
            }
            state.soundModelError?.let { error -> Text("Sound-model spectrogram unavailable: $error") }
          }
        }
      }
      if (state.durationMs > 0L && state.spectrogram != null) {
        val rowCount = ceil(state.durationMs.toDouble() / ANNOTATION_TIMELINE_ROW_DURATION_MS).toInt()
        items(rowCount) { rowIndex ->
          AnnotationTimelineRow(
            state = state,
            rowIndex = rowIndex,
            onAddBoundary = { positionMs ->
              if (!state.isTranscriptionPreparing) viewModel.addBoundary(positionMs)
            },
            onRemoveBoundary = { boundaryIndex ->
              if (!state.isTranscriptionPreparing) viewModel.removeBoundary(boundaryIndex)
            },
            onEditNote = { index ->
              if (!state.isTranscriptionPreparing) editingNoteIndex = index
            },
          )
        }
      }
    }
  }

  editingNoteIndex?.let { index ->
    if (index in state.notes.indices) {
      val currentPitch = state.notes[index].note
      NoteChoiceDialog(
        length = state.shakuhachiLength,
        currentPitch = currentPitch,
        canDelete = index > 0 && currentPitch != null,
        onDismiss = { editingNoteIndex = null },
        onChoose = { note, register ->
          viewModel.changeNote(index, note, register)
          editingNoteIndex = null
        },
        onDelete = {
          viewModel.deleteNote(index)
          editingNoteIndex = null
        },
      )
    }
  }
  if (showReport) {
    val songTitle = state.selectedSong?.title ?: "Unknown recording"
    val report =
      remember(songTitle, state.shakuhachiLength, state.notes) {
        AnnotationReportFormatter.format(songTitle, state.shakuhachiLength, ANNOTATION_BPM, state.notes)
      }
    AnnotationReportDialog(
      report = report,
      onDismiss = { showReport = false },
      onCopy = { coroutineScope.launch { clipboard.setClipEntry(report.toClipEntry()) } },
    )
  }
}

@Composable
private fun AnnotationTimelineRow(
  state: AnnotationUiState,
  rowIndex: Int,
  onAddBoundary: (Long) -> Unit,
  onRemoveBoundary: (Int) -> Unit,
  onEditNote: (Int) -> Unit,
) {
  val spectrogram = state.spectrogram ?: return
  val rowStartMs = rowIndex * ANNOTATION_TIMELINE_ROW_DURATION_MS
  val rowEndMs = min(rowStartMs + ANNOTATION_TIMELINE_ROW_DURATION_MS, state.durationMs)
  val rowDurationMs = rowEndMs - rowStartMs
  val soundModelSpectrogram = state.soundModelSpectrograms?.getOrNull(rowIndex)
  val visibleEvents =
    remember(state.notes, rowStartMs, rowEndMs) {
      state.notes.mapIndexedNotNull { index, event ->
        if (event.endMs <= rowStartMs || event.startMs >= rowEndMs) null else index to event
      }
    }
  val drawSpectrogram: DrawScope.() -> Unit =
    remember(spectrogram, rowStartMs, rowEndMs) {
      { drawSpectrogramRows(spectrogram, rowStartMs, rowEndMs) }
    }
  val drawSoundModelSpectrogram: DrawScope.() -> Unit =
    remember(soundModelSpectrogram, rowDurationMs) {
      { soundModelSpectrogram?.let { drawSpectrogramRows(it, 0L, rowDurationMs) } }
    }
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text("${formatTime(rowStartMs)} – ${formatTime(rowEndMs)}", style = MaterialTheme.typography.caption)
    Text("Recording", style = MaterialTheme.typography.caption)
    Box(modifier = Modifier.fillMaxWidth().height(100.dp)) {
      Canvas(modifier = Modifier.fillMaxSize(), onDraw = drawSpectrogram)
      Canvas(modifier = Modifier.fillMaxSize()) {
        drawPlaybackHead(state.playbackPositionMs, rowStartMs, rowEndMs, size.width, size.height)
      }
    }
    Text("Sound model · generated from current notes", style = MaterialTheme.typography.caption)
    Box(modifier = Modifier.fillMaxWidth().height(100.dp)) {
      Canvas(modifier = Modifier.fillMaxSize(), onDraw = drawSoundModelSpectrogram)
      Canvas(modifier = Modifier.fillMaxSize()) {
        drawPlaybackHead(state.playbackPositionMs, rowStartMs, rowEndMs, size.width, size.height)
      }
      if (soundModelSpectrogram == null && state.soundModelError == null) {
        Text(
          text = if (state.isSoundModelPreparing) "Generating…" else "Waiting for transcription…",
          modifier = Modifier.padding(4.dp),
          style = MaterialTheme.typography.caption,
        )
      }
    }
    BoxWithConstraints(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(64.dp)
          .background(MaterialTheme.colors.surface, RoundedCornerShape(4.dp))
          .pointerInput(state.notes, state.isAddingBoundary, rowStartMs, rowEndMs) {
            detectTapGestures { tap ->
              val positionMs = (rowStartMs + tap.x / size.width * (rowEndMs - rowStartMs)).toLong()
              if (state.isAddingBoundary) {
                onAddBoundary(positionMs)
              } else {
                val boundaryIndex =
                  state.notes.indices.firstOrNull { index ->
                    index > 0 && abs(state.notes[index].startMs - positionMs) <= 140L
                  }
                if (boundaryIndex != null) {
                  onRemoveBoundary(boundaryIndex)
                } else {
                  val noteIndex =
                    state.notes.indexOfFirst { event ->
                      positionMs >= event.startMs && positionMs < event.endMs
                    }
                  if (noteIndex >= 0) onEditNote(noteIndex)
                }
              }
            }
          },
    ) {
      val rowWidth = maxWidth
      Canvas(modifier = Modifier.fillMaxSize()) {
        visibleEvents.forEach { indexedEvent ->
          val eventIndex = indexedEvent.first
          val event = indexedEvent.second
          val visibleStart = max(event.startMs, rowStartMs)
          val visibleEnd = min(event.endMs, rowEndMs)
          val startX = ((visibleStart - rowStartMs).toFloat() / (rowEndMs - rowStartMs)) * size.width
          val endX = ((visibleEnd - rowStartMs).toFloat() / (rowEndMs - rowStartMs)) * size.width
          val pitchKey = event.note?.let { it.note.intervalFromRo + it.register.registerShift } ?: 0
          val noteColorIndex =
            (pitchKey % noteColors.size).let { index -> if (index < 0) index + noteColors.size else index }
          val color =
            if (event.note == null) {
              Color(0xFF3B4252)
            } else {
              noteColors[noteColorIndex]
            }
          drawRect(
            color = color.copy(alpha = 0.72f),
            topLeft = Offset(startX, 0f),
            size = Size((endX - startX).coerceAtLeast(1f), size.height),
          )
          if (eventIndex > 0 && event.startMs >= rowStartMs) {
            drawLine(Color.White.copy(alpha = 0.85f), Offset(startX, 0f), Offset(startX, size.height), strokeWidth = 2f)
          }
        }
        drawPlaybackHead(state.playbackPositionMs, rowStartMs, rowEndMs, size.width, size.height)
      }
      visibleEvents.forEach { indexedEvent ->
        val event = indexedEvent.second
        val visibleStart = max(event.startMs, rowStartMs)
        val visibleEnd = min(event.endMs, rowEndMs)
        val x = rowWidth * ((visibleStart - rowStartMs).toFloat() / (rowEndMs - rowStartMs))
        val width = rowWidth * ((visibleEnd - visibleStart).toFloat() / (rowEndMs - rowStartMs))
        if (width >= 28.dp) {
          Text(
            text = event.note?.let { "${it.note.name} ${it.register.name}" } ?: "REST",
            modifier = Modifier.offset(x = x, y = 6.dp).width(width).padding(horizontal = 2.dp),
            maxLines = 1,
            overflow = TextOverflow.Clip,
            style = MaterialTheme.typography.caption,
            color = Color.White,
          )
        }
      }
    }
    Canvas(modifier = Modifier.fillMaxWidth().height(1.dp)) {
      drawPlaybackHead(state.playbackPositionMs, rowStartMs, rowEndMs, size.width, size.height)
    }
    Spacer(Modifier.height(2.dp))
  }
}

@Composable
private fun AnnotationReportDialog(
  report: String,
  onDismiss: () -> Unit,
  onCopy: () -> Unit,
) {
  var copied by remember(report) { mutableStateOf(false) }
  Dialog(onDismissRequest = onDismiss) {
    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colors.surface) {
      Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Annotation timing and notes", style = MaterialTheme.typography.h6)
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(max = 360.dp)
              .verticalScroll(rememberScrollState()),
        ) {
          SelectionContainer {
            Text(report, style = MaterialTheme.typography.body2)
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Spacer(Modifier.weight(1f))
          TextButton(onClick = onDismiss) { Text("Close") }
          Button(
            onClick = {
              onCopy()
              copied = true
            },
          ) {
            Text(if (copied) "Copied" else "Copy report")
          }
        }
      }
    }
  }
}

@Composable
private fun NoteChoiceDialog(
  length: ShakuhachiLength,
  currentPitch: ShakuhachiNoteWithRegister?,
  canDelete: Boolean,
  onDismiss: () -> Unit,
  onChoose: (ShakuhachiNote, ShakuhachiRegister) -> Unit,
  onDelete: () -> Unit,
) {
  val pitches = remember(length) { ShakuhachiPitchDatabase.getPitchesWithRegister(length) }
  var selectedRegister by remember(currentPitch) { mutableStateOf(currentPitch?.register ?: ShakuhachiRegister.OTSU) }
  val noteOptions =
    remember(pitches, selectedRegister) {
      pitches.filter { pitch -> pitch.register == selectedRegister }.map { pitch -> pitch.note }
    }
  var selectedNote by
    remember(currentPitch) {
      mutableStateOf(currentPitch?.note?.takeIf { note -> pitches.any { pitch -> pitch.note == note } } ?: noteOptions.first())
    }

  Dialog(onDismissRequest = onDismiss) {
    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colors.surface) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Change note", style = MaterialTheme.typography.h6)
        HeroDropdown(
          label = "Register",
          options = ShakuhachiRegister.entries,
          selected = selectedRegister,
          onSelected = { register -> selectedRegister = register },
          optionToText = { register -> register.name },
        )
        HeroDropdown(
          label = "Note",
          options = noteOptions,
          selected = selectedNote,
          onSelected = { note -> selectedNote = note },
          optionToText = { note -> note.name },
        )
        if (currentPitch != null && !canDelete) {
          Text("The first event cannot be deleted because it has no previous duration to extend.")
        }
        Row(horizontalArrangement = Arrangement.SpaceBetween) {
          if (currentPitch != null) {
            TextButton(onClick = onDelete, enabled = canDelete) { Text("Delete note") }
          }
          Spacer(Modifier.weight(1f))
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Button(onClick = { onChoose(selectedNote, selectedRegister) }) { Text("Apply") }
        }
      }
    }
  }
}

private fun DrawScope.drawSpectrogramRows(
  spectrogram: SpectrogramData,
  rowStartMs: Long,
  rowEndMs: Long,
) {
  val hopMs = spectrogram.hopSizeSamples * 1000.0 / spectrogram.sampleRate
  val startFrame = (rowStartMs / hopMs).toInt().coerceAtLeast(0)
  val endFrame = ceil(rowEndMs / hopMs).toInt().coerceAtMost(spectrogram.frameCount)
  val visibleFrameCount = (endFrame - startFrame).coerceAtLeast(1)
  val cellWidth = size.width / visibleFrameCount
  val cellHeight = size.height / spectrogram.frequencyBandCount
  for (frame in startFrame until endFrame) {
    val x = (frame - startFrame) * cellWidth
    val offset = frame * spectrogram.frequencyBandCount
    for (band in 0 until spectrogram.frequencyBandCount) {
      val magnitude = spectrogram.magnitudes[offset + band].toInt() and 0xff
      val level = magnitude / 255f
      val color = Color(red = level, green = level * 0.55f, blue = 0.18f + level * 0.82f)
      drawRect(
        color = color,
        topLeft = Offset(x, size.height - (band + 1) * cellHeight),
        size = Size(cellWidth + 1f, cellHeight + 1f),
      )
    }
  }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPlaybackHead(
  positionMs: Long,
  rowStartMs: Long,
  rowEndMs: Long,
  width: Float,
  height: Float,
) {
  if (positionMs < rowStartMs || positionMs > rowEndMs || rowEndMs <= rowStartMs) return
  val x = (positionMs - rowStartMs).toFloat() / (rowEndMs - rowStartMs) * width
  drawLine(Color(0xFFFF5555), Offset(x, 0f), Offset(x, height), strokeWidth = 2f)
}

private fun formatTime(timeMs: Long): String {
  val seconds = (timeMs / 1000L).coerceAtLeast(0L)
  return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}
