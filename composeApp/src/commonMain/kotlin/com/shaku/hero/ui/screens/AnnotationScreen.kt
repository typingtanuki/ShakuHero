package com.shaku.hero.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.shaku.hero.audio.AcousticPitchEstimate
import com.shaku.hero.audio.PitchContourPoint
import com.shaku.hero.audio.SpectrogramData
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import com.shaku.hero.ui.components.HeroDropdown
import com.shaku.hero.ui.components.LabeledCheckboxRow
import com.shaku.hero.ui.components.PageHeader
import com.shaku.hero.ui.toClipEntry
import com.shaku.hero.viewmodel.ANNOTATION_BPM
import com.shaku.hero.viewmodel.ANNOTATION_TIMELINE_ROW_DURATION_MS
import com.shaku.hero.viewmodel.AnnotationNoteEvent
import com.shaku.hero.viewmodel.AnnotationReportFormatter
import com.shaku.hero.viewmodel.AnnotationTimelineEditor
import com.shaku.hero.viewmodel.AnnotationUiState
import com.shaku.hero.viewmodel.AnnotationViewModel
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.ln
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnnotationScreen(
  onBack: () -> Unit,
  viewModel: AnnotationViewModel = koinViewModel(),
) {
  val state by viewModel.uiState.collectAsState()
  val humanReferenceEvents =
    remember(state.selectedSong, state.notes) {
      val song = state.selectedSong
      if (song == null) {
        emptyList()
      } else {
        val firstAudioNoteMs = state.notes.firstOrNull { event -> event.note != null }?.startMs ?: 0L
        AnnotationTimelineEditor.fromScore(song, ANNOTATION_BPM, firstAudioNoteMs)
      }
    }
  var editingNoteIndex by remember { mutableStateOf<Int?>(null) }
  var selectedTimelineEventIndex by remember { mutableStateOf(0) }
  var showReport by remember { mutableStateOf(false) }
  val selectedEventIndex = selectedTimelineEventIndex.coerceIn(0, (state.notes.size - 1).coerceAtLeast(0))
  val selectedEvent = state.notes.getOrNull(selectedEventIndex)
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
              label = "Annotation recording",
              options = state.songs,
              selected = state.selectedSong ?: state.songs.first(),
              onSelected = viewModel::selectSong,
              optionToText = { song -> song.title },
            )
          } else {
            Text("No annotation recordings are available in this build.")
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
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Button(
              onClick = viewModel::togglePlayback,
              enabled = state.isAudioAvailable && !state.isPreparing,
            ) {
              Text(if (state.isPlaying) "Pause" else "Play")
            }
            Button(onClick = viewModel::stopPlayback, enabled = state.playbackPositionMs > 0L || state.isPlaying) {
              Text("Stop")
            }
            LabeledCheckboxRow(
              label = "Play generated notes in sync",
              checked = state.isGeneratedAudioEnabled,
              onCheckedChange = viewModel::setGeneratedAudioEnabled,
            )
            Button(
              onClick = { viewModel.setAddingBoundary(!state.isAddingBoundary) },
              enabled = state.notes.isNotEmpty() && !state.isTranscriptionPreparing,
            ) {
              Text(if (state.isAddingBoundary) "Tap timeline…" else "Add boundary")
            }
          }
          if (selectedEvent != null) {
            val selectedEventDescription = annotationTimelineEventDescription(selectedEventIndex, selectedEvent)
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Button(
                onClick = { selectedTimelineEventIndex = selectedEventIndex - 1 },
                enabled = selectedEventIndex > 0,
                modifier =
                  Modifier.semantics(mergeDescendants = true) {
                    contentDescription = "Previous event, currently $selectedEventDescription"
                  },
              ) {
                Text("Previous")
              }
              Text(
                text = selectedEventDescription,
                modifier =
                  Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) {
                      contentDescription = "Selected $selectedEventDescription of ${state.notes.size} events"
                    },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Button(
                onClick = { selectedTimelineEventIndex = selectedEventIndex + 1 },
                enabled = selectedEventIndex < state.notes.lastIndex,
                modifier =
                  Modifier.semantics(mergeDescendants = true) {
                    contentDescription = "Next event after $selectedEventDescription"
                  },
              ) {
                Text("Next")
              }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              TextButton(
                onClick = { editingNoteIndex = selectedEventIndex },
                enabled = !state.isTranscriptionPreparing,
                modifier =
                  Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) {
                      contentDescription = "Edit $selectedEventDescription"
                    },
              ) {
                Text("Edit")
              }
              TextButton(
                onClick = {
                  val midpointMs = selectedEvent.startMs + (selectedEvent.endMs - selectedEvent.startMs) / 2L
                  if (viewModel.addBoundary(midpointMs)) {
                    selectedTimelineEventIndex = selectedEventIndex + 1
                  }
                },
                enabled =
                  !state.isTranscriptionPreparing &&
                    AnnotationTimelineEditor.canSplitAtMidpoint(state.notes, selectedEventIndex),
                modifier =
                  Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) {
                      contentDescription = "Split $selectedEventDescription at midpoint"
                    },
              ) {
                Text("Split")
              }
              TextButton(
                onClick = {
                  if (viewModel.removeBoundary(selectedEventIndex)) {
                    selectedTimelineEventIndex = (selectedEventIndex - 1).coerceAtLeast(0)
                  }
                },
                enabled = !state.isTranscriptionPreparing && selectedEventIndex > 0,
                modifier =
                  Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) {
                      contentDescription = "Merge $selectedEventDescription with the previous event"
                    },
              ) {
                Text("Merge")
              }
            }
          }
          Text(state.status, style = MaterialTheme.typography.caption)
          if (state.durationMs > 0L) {
            Text(
              "Tap a note to edit its register and pitch. Keyboard and screen reader users can select events with Previous and Next, then choose Edit, Split, or Merge. Delete a note to extend the previous event; Add boundary allows a precise touch split. Grid lines mark 16th notes at 80 BPM; brighter lines mark beats.",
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
            humanReferenceEvents = humanReferenceEvents,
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
        acousticPitchEstimate = state.notes[index].acousticPitchEstimate,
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
  humanReferenceEvents: List<AnnotationNoteEvent>,
  onAddBoundary: (Long) -> Unit,
  onRemoveBoundary: (Int) -> Unit,
  onEditNote: (Int) -> Unit,
) {
  val spectrogram = state.spectrogram ?: return
  val rowStartMs = rowIndex * ANNOTATION_TIMELINE_ROW_DURATION_MS
  val rowEndMs = min(rowStartMs + ANNOTATION_TIMELINE_ROW_DURATION_MS, state.durationMs)
  val rowDurationMs = rowEndMs - rowStartMs
  val gridColor = MaterialTheme.colors.onSurface
  val soundModelSpectrogram = state.soundModelSpectrograms?.getOrNull(rowIndex)
  val visibleEvents =
    remember(state.notes, rowStartMs, rowEndMs) {
      state.notes.mapIndexedNotNull { index, event ->
        if (event.endMs <= rowStartMs || event.startMs >= rowEndMs) null else index to event
      }
    }
  val visibleHumanEvents =
    remember(humanReferenceEvents, rowStartMs, rowEndMs) {
      humanReferenceEvents.mapIndexedNotNull { index, event ->
        if (event.endMs <= rowStartMs || event.startMs >= rowEndMs) null else index to event
      }
    }
  val visiblePitchContour =
    remember(state.pitchContour, rowStartMs, rowEndMs) {
      state.pitchContour.filter { point ->
        point.timeMs >= rowStartMs.toDouble() - 25.0 && point.timeMs <= rowEndMs.toDouble() + 25.0
      }
    }
  val drawComparisonSpectrogram: DrawScope.() -> Unit =
    remember(spectrogram, soundModelSpectrogram, rowStartMs, rowEndMs) {
      { drawComparisonSpectrogramRows(spectrogram, soundModelSpectrogram, rowStartMs, rowEndMs) }
    }
  val pitchContourColor = MaterialTheme.colors.secondary

  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
      Text("Audio", style = MaterialTheme.typography.caption, color = Color(0xFFFF2020))
      Text("+", style = MaterialTheme.typography.caption)
      Text("Generated tone", style = MaterialTheme.typography.caption, color = Color(0xFF0080FF))
      Text("· overlap is green", style = MaterialTheme.typography.caption)
    }
    Text(
      "F0 contour · opacity reflects pYIN periodicity support, not accuracy",
      style = MaterialTheme.typography.caption,
      color = pitchContourColor,
    )
    Box(modifier = Modifier.fillMaxWidth().height(80.dp).background(Color.Black)) {
      Canvas(modifier = Modifier.fillMaxSize(), onDraw = drawComparisonSpectrogram)
      Canvas(modifier = Modifier.fillMaxSize()) {
        drawSixteenthGrid(rowStartMs, rowEndMs, Color.White)
        drawPitchContour(
          points = visiblePitchContour,
          sampleRate = spectrogram.sampleRate,
          rowStartMs = rowStartMs,
          rowEndMs = rowEndMs,
          color = pitchContourColor,
        )
        drawPlaybackHead(state.playbackPositionMs, rowStartMs, rowEndMs, size.width, size.height)
      }
      if (soundModelSpectrogram == null && state.soundModelError == null) {
        Text(
          text = if (state.isSoundModelPreparing) "Generating…" else "Waiting for transcription…",
          modifier = Modifier.padding(4.dp),
          style = MaterialTheme.typography.caption,
          color = Color.White,
        )
      }
    }
    Text("Automatic audio transcription", style = MaterialTheme.typography.caption)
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
          drawRect(
            color = annotationNoteColor(event).copy(alpha = 0.72f),
            topLeft = Offset(startX, 0f),
            size = Size((endX - startX).coerceAtLeast(1f), size.height),
          )
          if (eventIndex > 0 && event.startMs >= rowStartMs) {
            drawLine(Color.White.copy(alpha = 0.85f), Offset(startX, 0f), Offset(startX, size.height), strokeWidth = 2f)
          }
        }
        drawSixteenthGrid(rowStartMs, rowEndMs, gridColor)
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
            text =
              event.note?.let { "${it.note.name} ${it.register.name}" }?.let { noteLabel ->
                if ((event.acousticPitchEstimate?.pitchTableAlternatives?.size ?: 0) > 1) "? $noteLabel" else noteLabel
              } ?: "REST",
            modifier = Modifier.offset(x = x, y = 6.dp).width(width).padding(horizontal = 2.dp),
            maxLines = 1,
            overflow = TextOverflow.Clip,
            style = MaterialTheme.typography.caption,
            color = Color.White,
          )
        }
      }
    }
    Text("Human-validated notation", style = MaterialTheme.typography.caption)
    BoxWithConstraints(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(24.dp)
          .background(MaterialTheme.colors.surface, RoundedCornerShape(4.dp)),
    ) {
      val rowWidth = maxWidth
      Canvas(modifier = Modifier.fillMaxSize()) {
        visibleHumanEvents.forEach { indexedEvent ->
          val eventIndex = indexedEvent.first
          val event = indexedEvent.second
          val visibleStart = max(event.startMs, rowStartMs)
          val visibleEnd = min(event.endMs, rowEndMs)
          val startX = ((visibleStart - rowStartMs).toFloat() / (rowEndMs - rowStartMs)) * size.width
          val endX = ((visibleEnd - rowStartMs).toFloat() / (rowEndMs - rowStartMs)) * size.width
          drawRect(
            color = annotationNoteColor(event).copy(alpha = 0.72f),
            topLeft = Offset(startX, 0f),
            size = Size((endX - startX).coerceAtLeast(1f), size.height),
          )
          if (eventIndex > 0 && event.startMs >= rowStartMs) {
            drawLine(Color.White.copy(alpha = 0.85f), Offset(startX, 0f), Offset(startX, size.height), strokeWidth = 2f)
          }
        }
        drawSixteenthGrid(rowStartMs, rowEndMs, gridColor)
        drawPlaybackHead(state.playbackPositionMs, rowStartMs, rowEndMs, size.width, size.height)
      }
      visibleHumanEvents.forEach { indexedEvent ->
        val event = indexedEvent.second
        val visibleStart = max(event.startMs, rowStartMs)
        val visibleEnd = min(event.endMs, rowEndMs)
        val x = rowWidth * ((visibleStart - rowStartMs).toFloat() / (rowEndMs - rowStartMs))
        val width = rowWidth * ((visibleEnd - visibleStart).toFloat() / (rowEndMs - rowStartMs))
        if (width >= 28.dp) {
          Text(
            text = event.note?.let { "${it.note.name} ${it.register.name}" } ?: "REST",
            modifier = Modifier.offset(x = x, y = 2.dp).width(width).padding(horizontal = 2.dp),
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
  acousticPitchEstimate: AcousticPitchEstimate?,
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
        acousticPitchEstimate?.let { estimate ->
          Text("Acoustic F0 median: ${estimate.medianFrequencyHz} Hz")
          if (estimate.pitchTableAlternatives.size > 1) {
            val candidates =
              estimate.pitchTableAlternatives.joinToString { candidate ->
                "${candidate.note.name} ${candidate.register.name} (${candidate.centsFromMedian} cents)"
              }
            Text("Similar pitch-table identities (within 5 cents of closest): $candidates")
            Text("Pitch matching does not determine fingering or player intent. Confirm the notation manually.")
          }
        }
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

private fun annotationTimelineEventDescription(
  eventIndex: Int,
  event: AnnotationNoteEvent,
): String {
  val noteDescription = event.note?.let { note -> "${note.note.name} ${note.register.name}" } ?: "REST"
  val alternatives = event.acousticPitchEstimate?.pitchTableAlternatives.orEmpty()
  val ambiguityDescription =
    if (alternatives.size > 1) {
      val candidates = alternatives.joinToString { candidate -> "${candidate.note.name} ${candidate.register.name}" }
      ", ambiguous pitch-table identity; measured F0 ${event.acousticPitchEstimate?.medianFrequencyHz} Hz; candidates $candidates"
    } else {
      ""
    }
  return "Event ${eventIndex + 1}: $noteDescription$ambiguityDescription"
}

private fun annotationNoteColor(event: AnnotationNoteEvent): Color {
  val note = event.note ?: return Color(0xFF3B4252)
  val pitchKey = note.note.intervalFromRo + note.register.registerShift
  val colorIndex = (pitchKey % noteColors.size).let { index -> if (index < 0) index + noteColors.size else index }
  return noteColors[colorIndex]
}

internal fun pitchContourYFraction(
  frequencyHz: Float,
  sampleRate: Int,
): Float? {
  val minimumFrequencyHz = 80.0
  val maximumFrequencyHz = min(8_000.0, sampleRate / 2.0)
  if (!frequencyHz.isFinite() || frequencyHz < minimumFrequencyHz || frequencyHz > maximumFrequencyHz) return null
  val logarithmicRange = ln(maximumFrequencyHz / minimumFrequencyHz)
  if (logarithmicRange <= 0.0) return null
  return (1.0 - ln(frequencyHz / minimumFrequencyHz) / logarithmicRange).toFloat()
}

private fun DrawScope.drawPitchContour(
  points: List<PitchContourPoint>,
  sampleRate: Int,
  rowStartMs: Long,
  rowEndMs: Long,
  color: Color,
) {
  if (rowEndMs <= rowStartMs) return
  val rowDurationMs = (rowEndMs - rowStartMs).toDouble()
  var previousPoint: PitchContourPoint? = null
  var previousPosition: Offset? = null
  points.forEach { point ->
    val yFraction = point.frequencyHz?.let { frequency -> pitchContourYFraction(frequency, sampleRate) }
    if (yFraction == null) {
      previousPoint = null
      previousPosition = null
      return@forEach
    }
    val position =
      Offset(
        ((point.timeMs - rowStartMs) / rowDurationMs).toFloat() * size.width,
        yFraction * size.height,
      )
    val previous = previousPoint
    val previousOffset = previousPosition
    if (previous != null && previousOffset != null && point.timeMs - previous.timeMs <= 25.0) {
      val support = ((previous.periodicityEvidence + point.periodicityEvidence) * 0.5f).coerceIn(0f, 1f)
      drawLine(
        color = color.copy(alpha = 0.2f + support * 0.8f),
        start = previousOffset,
        end = position,
        strokeWidth = 2f,
      )
    }
    previousPoint = point
    previousPosition = position
  }
}

private fun DrawScope.drawComparisonSpectrogramRows(
  audio: SpectrogramData,
  generated: SpectrogramData?,
  rowStartMs: Long,
  rowEndMs: Long,
) {
  if (rowEndMs <= rowStartMs || audio.frameCount == 0 || audio.frequencyBandCount == 0) return
  val audioHopMs = audio.hopSizeSamples * 1000.0 / audio.sampleRate
  val startFrame = (rowStartMs.toDouble() / audioHopMs).toInt().coerceAtLeast(0)
  val endFrame = ceil(rowEndMs.toDouble() / audioHopMs).toInt().coerceAtMost(audio.frameCount)
  if (endFrame <= startFrame) return
  val visibleFrameCount = endFrame - startFrame
  val cellWidth = size.width / visibleFrameCount
  val cellHeight = size.height / audio.frequencyBandCount
  val generatedHopMs =
    generated
      ?.takeIf { spectrogram -> spectrogram.frameCount > 0 && spectrogram.frequencyBandCount > 0 }
      ?.let { spectrogram -> spectrogram.hopSizeSamples * 1000.0 / spectrogram.sampleRate }
  for (frame in startFrame until endFrame) {
    val x = (frame - startFrame) * cellWidth
    val relativeTimeMs = (frame * audioHopMs - rowStartMs).coerceAtLeast(0.0)
    val generatedFrame =
      if (generated != null && generatedHopMs != null) {
        (relativeTimeMs / generatedHopMs).toInt().coerceIn(0, generated.frameCount - 1)
      } else {
        -1
      }
    val audioOffset = frame * audio.frequencyBandCount
    val generatedOffset = if (generatedFrame >= 0) generatedFrame * (generated?.frequencyBandCount ?: 0) else 0
    for (band in 0 until audio.frequencyBandCount) {
      val audioLevel = (audio.magnitudes[audioOffset + band].toInt() and 0xff) / 255f
      val generatedBand =
        if (generated != null && generated.frequencyBandCount > 0) {
          band * generated.frequencyBandCount / audio.frequencyBandCount
        } else {
          0
        }
      val generatedLevel =
        if (generated != null && generatedFrame >= 0) {
          (generated.magnitudes[generatedOffset + generatedBand].toInt() and 0xff) / 255f
        } else {
          0f
        }
      val audioDisplayLevel = spectrogramDisplayLevel(audioLevel)
      val generatedDisplayLevel = spectrogramDisplayLevel(generatedLevel)
      val comparisonColor =
        when {
          audioDisplayLevel > 0f && generatedDisplayLevel > 0f ->
            Color(0xFF00FF00).copy(alpha = min(audioDisplayLevel, generatedDisplayLevel))
          audioDisplayLevel > 0f -> Color(0xFFFF2020).copy(alpha = audioDisplayLevel)
          generatedDisplayLevel > 0f -> Color(0xFF0080FF).copy(alpha = generatedDisplayLevel)
          else -> Color.Black
        }
      drawRect(
        color = comparisonColor,
        topLeft = Offset(x, size.height - (band + 1) * cellHeight),
        size = Size(cellWidth + 1f, cellHeight + 1f),
      )
    }
  }
}

private const val SPECTROGRAM_NOISE_FLOOR = 0.05f

private fun spectrogramDisplayLevel(level: Float): Float =
  ((level - SPECTROGRAM_NOISE_FLOOR) / (1f - SPECTROGRAM_NOISE_FLOOR)).coerceIn(0f, 1f)

private fun DrawScope.drawSixteenthGrid(
  rowStartMs: Long,
  rowEndMs: Long,
  color: Color,
) {
  if (rowEndMs <= rowStartMs) return
  val sixteenthDurationMs = 60_000.0 / (ANNOTATION_BPM * 4.0)
  var divisionIndex = ceil(rowStartMs.toDouble() / sixteenthDurationMs).toInt()
  while (true) {
    val divisionTimeMs = divisionIndex * sixteenthDurationMs
    if (divisionTimeMs >= rowEndMs.toDouble()) break
    val x =
      (
        (divisionTimeMs - rowStartMs.toDouble()) / (rowEndMs - rowStartMs).toDouble() * size.width
      ).toFloat()
    val isBeat = divisionIndex % 4 == 0
    drawLine(
      color = color.copy(alpha = if (isBeat) 0.48f else 0.24f),
      start = Offset(x, 0f),
      end = Offset(x, size.height),
      strokeWidth = if (isBeat) 1.5f else 1f,
    )
    divisionIndex++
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
