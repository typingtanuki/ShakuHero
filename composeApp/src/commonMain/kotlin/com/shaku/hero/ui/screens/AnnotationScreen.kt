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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Button
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Slider
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.shaku.hero.audio.AcousticPitchEstimate
import com.shaku.hero.audio.PitchContourPoint
import com.shaku.hero.audio.SpectrogramData
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.SongNoteFilterSummary
import com.shaku.hero.data.matchesSearchQuery
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import com.shaku.hero.ui.components.HeroDropdown
import com.shaku.hero.ui.components.PageHeader
import com.shaku.hero.ui.components.songSelectionSection
import com.shaku.hero.ui.toClipEntry
import com.shaku.hero.viewmodel.ANNOTATION_BPM
import com.shaku.hero.viewmodel.ANNOTATION_MAX_BPM
import com.shaku.hero.viewmodel.ANNOTATION_MIN_BPM
import com.shaku.hero.viewmodel.ANNOTATION_TIMELINE_ROW_DURATION_MS
import com.shaku.hero.viewmodel.AnnotationAnalysisStage
import com.shaku.hero.viewmodel.AnnotationNoteEvent
import com.shaku.hero.viewmodel.AnnotationPlaybackMode
import com.shaku.hero.viewmodel.AnnotationPlaybackSpeed
import com.shaku.hero.viewmodel.AnnotationReportFormatter
import com.shaku.hero.viewmodel.AnnotationTextCodec
import com.shaku.hero.viewmodel.AnnotationTimelineEditor
import com.shaku.hero.viewmodel.AnnotationUiState
import com.shaku.hero.viewmodel.AnnotationViewModel
import com.shaku.hero.viewmodel.DifficultyFilters
import com.shaku.hero.viewmodel.HeroUiState
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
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

@Composable
internal fun AnnotationSongSelectionScreen(
  onBack: () -> Unit,
  onSelectSong: (ShakuhachiSong) -> Unit,
  onResumeDraft: (String) -> Unit,
  viewModel: AnnotationViewModel = koinViewModel(),
) {
  val state by viewModel.uiState.collectAsState()
  val latestDraft = remember(viewModel) { viewModel.latestDraft() }
  var difficulty by remember { mutableStateOf(DifficultyFilters()) }
  var searchQuery by rememberSaveable { mutableStateOf("") }
  val visibleSongs =
    remember(state.songs, difficulty, searchQuery) {
      state.songs.filter { song ->
        val notes = song.noteFilterSummary ?: SongNoteFilterSummary.fromNotes(song.notes)
        song.matchesSearchQuery(searchQuery) &&
          (difficulty.enableKanFilter || !notes.hasKan) &&
          (difficulty.enableDaiKanFilter || !notes.hasDaiKan) &&
          (difficulty.enableMeriFilter || !notes.hasMeri) &&
          (difficulty.enableDaiMeriFilter || !notes.hasDaiMeri)
      }
    }
  Column(modifier = Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    PageHeader(title = "Select a song to annotate", onBack = onBack, backDescription = "Back to Tools")
    if (latestDraft != null) {
      Button(onClick = { onResumeDraft(latestDraft.id) }, modifier = Modifier.fillMaxWidth()) {
        Text("Resume draft: ${latestDraft.title}")
      }
    }
    songSelectionSection(
      uiState = HeroUiState(availableSongs = visibleSongs, filters = difficulty, searchQuery = searchQuery),
      onSongSelected = onSelectSong,
      onDeleteSavedSong = {},
      onFiltersChanged = { difficulty = it },
      onSearchQueryChanged = { searchQuery = it },
      onClearError = {},
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnnotationScreen(
  onBack: () -> Unit,
  initialSong: ShakuhachiSong? = null,
  initialDraftId: String? = null,
  onUseReviewedResult: (ShakuhachiSong) -> Unit = {},
  viewModel: AnnotationViewModel = koinViewModel(),
) {
  val state by viewModel.uiState.collectAsState()
  val humanReferenceEvents = state.humanReferenceEvents
  var editingNoteIndex by remember { mutableStateOf<Int?>(null) }
  var editingTimingIndex by remember { mutableStateOf<Int?>(null) }
  var focusedEventIndex by remember(state.selectedSong?.id) { mutableStateOf<Int?>(null) }
  var popupEventIndex by remember { mutableStateOf<Int?>(null) }
  var popupRowIndex by remember { mutableStateOf<Int?>(null) }
  var popupPage by remember { mutableStateOf(AnnotationNotePopupPage.ACTIONS) }
  var showReport by remember { mutableStateOf(false) }
  var showPlaybackSettings by remember { mutableStateOf(false) }
  var showAnnotationTransfer by remember { mutableStateOf(false) }
  var controlsExpanded by rememberSaveable { mutableStateOf(true) }
  val controlsScrollState = rememberScrollState()
  val timelineListState = rememberLazyListState()
  val selectedEventIndex = (state.selectedEventIndex ?: 0).coerceIn(0, (state.notes.size - 1).coerceAtLeast(0))
  val selectedEvent = state.notes.getOrNull(selectedEventIndex)
  val selectTimelineEvent: (Int) -> Unit = { index ->
    viewModel.selectEvent(index)
    if (focusedEventIndex != null) focusedEventIndex = index
  }
  val showNoteActions: (Int, Int) -> Unit = { index, rowIndex ->
    selectTimelineEvent(index)
    popupEventIndex = index
    popupRowIndex = rowIndex
    popupPage = AnnotationNotePopupPage.ACTIONS
  }
  val clipboard = LocalClipboard.current
  val coroutineScope = rememberCoroutineScope()
  DisposableEffect(viewModel, initialSong, initialDraftId) {
    if (initialDraftId != null) {
      viewModel.openImportedDraft(initialDraftId)
    } else if (initialSong != null) {
      viewModel.selectSong(initialSong)
    }
    viewModel.onScreenEntered()
    onDispose { viewModel.onScreenExited() }
  }
  LaunchedEffect(state.selectedEventIndex) {
    if (focusedEventIndex != null) focusedEventIndex = state.selectedEventIndex
  }
  val rowCount =
    if (state.spectrogram != null) {
      ceil(state.durationMs.toDouble() / ANNOTATION_TIMELINE_ROW_DURATION_MS).toInt()
    } else {
      0
    }
  LaunchedEffect(focusedEventIndex, selectedEventIndex, state.notes, rowCount) {
    if (rowCount == 0) return@LaunchedEffect
    val selected = state.notes.getOrNull(focusedEventIndex ?: selectedEventIndex) ?: return@LaunchedEffect
    val rowIndex = (selected.startMs / ANNOTATION_TIMELINE_ROW_DURATION_MS).toInt().coerceIn(0, rowCount - 1)
    timelineListState.animateScrollToItem(if (focusedEventIndex != null) 0 else rowIndex)
  }
  Column(modifier = Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    PageHeader(
      title = state.selectedSong?.title ?: "Audio annotation",
      onBack = {
        coroutineScope.launch {
          if (viewModel.flushDraft()) onBack()
        }
      },
      backDescription = "Back from audio annotation",
      actions = {
        TextButton(
          onClick = { showAnnotationTransfer = true },
          enabled = state.durationMs > 0L && !state.isTranscriptionPreparing && !state.hasDraftDurationMismatch,
        ) { Text("Save / Load") }
        TextButton(
          onClick = { showReport = true },
          enabled = state.notes.isNotEmpty() && !state.hasDraftDurationMismatch,
        ) { Text("Text report") }
        TextButton(
          onClick = {
            coroutineScope.launch {
              val song = viewModel.useReviewedResult() ?: return@launch
              if (!viewModel.flushDraft()) return@launch
              onUseReviewedResult(song)
            }
          },
          enabled =
            state.isLocalAudioDraft &&
              !state.hasDraftDurationMismatch &&
              !state.isTranscriptionPreparing &&
              state.durationMs > 0L &&
              state.notes.isNotEmpty(),
        ) { Text("Use reviewed result") }
      },
    )
    if (state.isLocalAudioDraft) {
      Text(
        text = "Local audio draft · not independently verified ground truth",
        style = MaterialTheme.typography.caption,
        color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f),
      )
    }
    val preparationStatus =
      when (state.analysisStage) {
        AnnotationAnalysisStage.DECODING -> "Decoding recording…"
        AnnotationAnalysisStage.TRANSCRIBING -> "Transcribing notes and estimating source tempo…"
        AnnotationAnalysisStage.BUILDING_TIMELINE -> if (state.isSpectrogramPreparing) null else "Building annotation timeline…"
        null -> state.status
      }
    if (preparationStatus != null) {
      Text(preparationStatus, style = MaterialTheme.typography.caption)
    }
    if (state.isSpectrogramPreparing) {
      Text(
        "Generating audio spectrogram · ${(state.spectrogramGenerationProgress * 100f).roundToInt()}%",
        style = MaterialTheme.typography.caption,
      )
      LinearProgressIndicator(progress = state.spectrogramGenerationProgress, modifier = Modifier.fillMaxWidth())
    }
    TextButton(onClick = { controlsExpanded = !controlsExpanded }) {
      Text(if (controlsExpanded) "Hide controls" else "Show controls")
    }
    if (controlsExpanded) {
      Box(
        modifier =
          Modifier.fillMaxWidth().layout { measurable, constraints ->
            // Keep timeline space available even when the controls overflow in landscape.
            val panelConstraints =
              if (constraints.hasBoundedHeight) constraints.copy(maxHeight = constraints.maxHeight * 3 / 5) else constraints
            val panel = measurable.measure(panelConstraints)
            layout(panel.width, panel.height) { panel.placeRelative(0, 0) }
          },
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(controlsScrollState),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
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
              enabled = state.isPlaying || annotationPlaybackEnabled(state),
            ) {
              Text(if (state.isPlaying) "Pause" else "Play")
            }
            Button(onClick = viewModel::stopPlayback, enabled = state.playbackPositionMs > 0L || state.isPlaying) {
              Text("Stop")
            }
            TextButton(onClick = { showPlaybackSettings = true }, enabled = state.selectedSong != null) {
              Text("Playback")
            }
            Button(
              onClick = { viewModel.setAddingBoundary(!state.isAddingBoundary) },
              enabled = state.notes.isNotEmpty() && !state.isTranscriptionPreparing && !state.hasDraftDurationMismatch,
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
                onClick = { selectTimelineEvent(selectedEventIndex - 1) },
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
                onClick = { selectTimelineEvent(selectedEventIndex + 1) },
                enabled = selectedEventIndex < state.notes.lastIndex,
                modifier =
                  Modifier.semantics(mergeDescendants = true) {
                    contentDescription = "Next event after $selectedEventDescription"
                  },
              ) {
                Text("Next")
              }
            }
            FlowRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              TextButton(onClick = viewModel::undo, enabled = state.canUndo && !state.hasDraftDurationMismatch) {
                Text("Undo")
              }
              TextButton(onClick = viewModel::redo, enabled = state.canRedo && !state.hasDraftDurationMismatch) {
                Text("Redo")
              }
              TextButton(
                onClick = { viewModel.playSelectedEventWithContext(selectedEventIndex) },
                enabled = annotationPlaybackEnabled(state),
                modifier =
                  Modifier.semantics(mergeDescendants = true) {
                    contentDescription = "Play selected event with context"
                  },
              ) {
                Text("Play span")
              }
              TextButton(
                onClick = {
                  if (state.isLoopingSpan) {
                    viewModel.pausePlayback()
                  } else {
                    viewModel.playSelectedEventWithContext(selectedEventIndex, loop = true)
                  }
                },
                enabled = state.isLoopingSpan || (annotationPlaybackEnabled(state) && !state.hasDraftDurationMismatch),
              ) {
                Text(if (state.isLoopingSpan) "Stop span loop" else "Loop span")
              }
              TextButton(
                onClick = {
                  focusedEventIndex = if (focusedEventIndex == selectedEventIndex) null else selectedEventIndex
                },
                enabled = state.spectrogram != null,
              ) {
                Text(if (focusedEventIndex == selectedEventIndex) "Full timeline" else "Focus")
              }
              TextButton(
                onClick = { editingNoteIndex = selectedEventIndex },
                enabled = !state.isTranscriptionPreparing && !state.hasDraftDurationMismatch,
                modifier =
                  Modifier.semantics(mergeDescendants = true) {
                    contentDescription = "Edit $selectedEventDescription"
                  },
              ) {
                Text("Edit pitch")
              }
              TextButton(
                onClick = { editingTimingIndex = selectedEventIndex },
                enabled = !state.isTranscriptionPreparing && !state.hasDraftDurationMismatch,
              ) {
                Text("Time (ms)")
              }
              TextButton(
                onClick = { viewModel.markEventAsRest(selectedEventIndex) },
                enabled =
                  selectedEvent.note != null &&
                    !state.isTranscriptionPreparing &&
                    !state.hasDraftDurationMismatch,
              ) {
                Text("Rest")
              }
              TextButton(
                onClick = {
                  val midpointMs = selectedEvent.startMs + (selectedEvent.endMs - selectedEvent.startMs) / 2L
                  if (viewModel.addBoundary(midpointMs)) selectTimelineEvent(selectedEventIndex + 1)
                },
                enabled =
                  !state.isTranscriptionPreparing &&
                    !state.hasDraftDurationMismatch &&
                    AnnotationTimelineEditor.canSplitAtMidpoint(state.notes, selectedEventIndex),
                modifier =
                  Modifier.semantics(mergeDescendants = true) {
                    contentDescription = "Split $selectedEventDescription at midpoint"
                  },
              ) {
                Text("Split")
              }
              TextButton(
                onClick = {
                  if (viewModel.splitSelectedEventAtPlayhead(selectedEventIndex)) selectTimelineEvent(selectedEventIndex + 1)
                },
                enabled =
                  !state.isTranscriptionPreparing &&
                    !state.hasDraftDurationMismatch &&
                    AnnotationTimelineEditor.canSplitAt(state.notes, selectedEventIndex, state.playbackPositionMs),
              ) {
                Text("Split at playhead")
              }
              TextButton(
                onClick = {
                  if (viewModel.removeBoundary(selectedEventIndex)) selectTimelineEvent((selectedEventIndex - 1).coerceAtLeast(0))
                },
                enabled = !state.isTranscriptionPreparing && !state.hasDraftDurationMismatch && selectedEventIndex > 0,
                modifier =
                  Modifier.semantics(mergeDescendants = true) {
                    contentDescription = "Merge $selectedEventDescription with the previous event"
                  },
              ) {
                Text("Merge")
              }
            }
          }
          if (state.durationMs > 0L) {
            Text(
              if (state.isLocalAudioDraft) {
                "Tap a generated event to select it; use Play span to audition it with context, Focus to zoom, Time (ms) for exact boundaries, Rest to mark a pause, and Undo/Redo to reverse edits. Local audio has no independent notation reference; generated notes and pitch contour are evidence, not ground truth. Previous and Next keep these controls keyboard- and screen-reader-accessible."
              } else {
                "Tap a generated event to select it; use Play span to audition it with context, Focus to zoom, Time (ms) for exact boundaries, Rest, and Undo/Redo. The lower half is the read-only score reference. Save / Load keeps exact event times in milliseconds; Previous and Next make event controls accessible to keyboard and screen-reader users."
              },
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
          if (state.spectrogram != null) {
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
    }
    LazyColumn(
      state = timelineListState,
      modifier = Modifier.weight(1f).semantics { contentDescription = "Annotation timeline" },
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (state.durationMs > 0L && state.spectrogram != null) {
        val focusedNote = focusedEventIndex?.let { index -> state.notes.getOrNull(index) }
        if (focusedNote != null) {
          val rowIndex = (focusedNote.startMs / ANNOTATION_TIMELINE_ROW_DURATION_MS).toInt()
          val rowStartMs = rowIndex * ANNOTATION_TIMELINE_ROW_DURATION_MS
          val rowEndMs = min(rowStartMs + ANNOTATION_TIMELINE_ROW_DURATION_MS, state.durationMs)
          val windowStartMs = max(rowStartMs, focusedNote.startMs - 1_500L)
          val windowEndMs = min(rowEndMs, focusedNote.endMs + 1_500L)
          item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                "Focused ${annotationTimelineEventDescription(focusedEventIndex ?: selectedEventIndex, focusedNote)} · " +
                  "${formatTime(windowStartMs)}–${formatTime(windowEndMs)}",
                style = MaterialTheme.typography.caption,
              )
              AnnotationTimelineRow(
                state = state,
                humanReferenceEvents = humanReferenceEvents,
                rowIndex = rowIndex,
                popupEventIndex = popupEventIndex,
                popupRowIndex = popupRowIndex,
                popupPage = popupPage,
                onPopupPageChange = { page -> popupPage = page },
                onDismissNotePopup = {
                  popupEventIndex = null
                  popupRowIndex = null
                },
                onSelectNote = { index -> showNoteActions(index, rowIndex) },
                onAddBoundary = { positionMs ->
                  if (!state.isTranscriptionPreparing) viewModel.addBoundary(positionMs)
                },
                onEditNote = { index ->
                  if (!state.isTranscriptionPreparing) editingNoteIndex = index
                },
                onShiftStart = { index, direction ->
                  if (!state.isTranscriptionPreparing) viewModel.shiftNoteStart(index, direction)
                },
                onShiftEnd = { index, direction ->
                  if (!state.isTranscriptionPreparing) viewModel.shiftNoteEnd(index, direction)
                },
                windowStartMs = windowStartMs,
                windowEndMs = windowEndMs,
              )
            }
          }
        } else {
          items(rowCount) { rowIndex ->
            AnnotationTimelineRow(
              state = state,
              humanReferenceEvents = humanReferenceEvents,
              rowIndex = rowIndex,
              popupEventIndex = popupEventIndex,
              popupRowIndex = popupRowIndex,
              popupPage = popupPage,
              onPopupPageChange = { page -> popupPage = page },
              onDismissNotePopup = {
                popupEventIndex = null
                popupRowIndex = null
              },
              onSelectNote = { index -> showNoteActions(index, rowIndex) },
              onAddBoundary = { positionMs ->
                if (!state.isTranscriptionPreparing) viewModel.addBoundary(positionMs)
              },
              onEditNote = { index ->
                if (!state.isTranscriptionPreparing) editingNoteIndex = index
              },
              onShiftStart = { index, direction ->
                if (!state.isTranscriptionPreparing) viewModel.shiftNoteStart(index, direction)
              },
              onShiftEnd = { index, direction ->
                if (!state.isTranscriptionPreparing) viewModel.shiftNoteEnd(index, direction)
              },
            )
          }
        }
      }
    }
  }

  if (showPlaybackSettings) {
    AnnotationPlaybackDialog(
      state = state,
      onGeneratedBpmChanged = viewModel::setGeneratedSongBpm,
      onPlaybackModeChanged = viewModel::setPlaybackMode,
      onPlaybackSpeedChanged = viewModel::setPlaybackSpeed,
      onDismiss = { showPlaybackSettings = false },
    )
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
        onChooseRest = {
          viewModel.markEventAsRest(index)
          editingNoteIndex = null
        },
        onDelete = {
          viewModel.deleteNote(index)
          editingNoteIndex = null
        },
      )
    }
  }
  editingTimingIndex?.let { index ->
    state.notes.getOrNull(index)?.let { event ->
      AnnotationTimingDialog(
        event = event,
        durationMs = state.durationMs,
        onDismiss = { editingTimingIndex = null },
        onApply = { startMs, endMs -> viewModel.setEventBounds(index, startMs, endMs) },
      )
    }
  }
  if (showReport) {
    val songTitle = state.selectedSong?.title ?: "Unknown recording"
    val report =
      remember(
        songTitle,
        state.shakuhachiLength,
        state.sourceAudioBpm,
        state.sourceTempoConfidence,
        state.generatedSongBpm,
        state.notes,
      ) {
        AnnotationReportFormatter.format(
          songTitle,
          state.shakuhachiLength,
          state.sourceAudioBpm,
          state.sourceTempoConfidence,
          state.generatedSongBpm,
          state.notes,
        )
      }
    AnnotationReportDialog(
      report = report,
      onDismiss = { showReport = false },
      onCopy = { coroutineScope.launch { clipboard.setClipEntry(report.toClipEntry()) } },
    )
  }
  if (showAnnotationTransfer) {
    val song = state.selectedSong
    val exportText =
      remember(song?.id, state.shakuhachiLength, state.durationMs, state.notes, state.draftSourceFingerprint) {
        song?.let { selectedSong ->
          val provenance =
            state.draftSourceFingerprint?.let { fingerprint ->
              "local-audio;sha256=$fingerprint;review=unverified"
            }
          AnnotationTextCodec.format(
            selectedSong.id,
            state.shakuhachiLength,
            state.durationMs,
            state.notes,
            provenance,
          )
        } ?: ""
      }
    AnnotationTransferDialog(
      initialText = exportText,
      onDismiss = { showAnnotationTransfer = false },
      onCopy = { text -> coroutineScope.launch { clipboard.setClipEntry(text.toClipEntry()) } },
      onLoad = { text ->
        val error = viewModel.loadAnnotations(text)
        if (error == null) showAnnotationTransfer = false
        error
      },
    )
  }
}

@Composable
private fun AnnotationPlaybackDialog(
  state: AnnotationUiState,
  onGeneratedBpmChanged: (Int) -> Unit,
  onPlaybackModeChanged: (AnnotationPlaybackMode) -> Unit,
  onPlaybackSpeedChanged: (AnnotationPlaybackSpeed) -> Unit,
  onDismiss: () -> Unit,
) {
  var generatedBpmText by remember(state.generatedSongBpm) { mutableStateOf(state.generatedSongBpm.toString()) }
  val isBpmValid = generatedBpmText.toIntOrNull()?.let { it in ANNOTATION_MIN_BPM..ANNOTATION_MAX_BPM } == true
  val sourceConfidence = state.sourceTempoConfidence
  Dialog(onDismissRequest = onDismiss) {
    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colors.surface) {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("Playback", style = MaterialTheme.typography.h6)
        OutlinedTextField(
          value = state.sourceAudioBpm?.toString() ?: "—",
          onValueChange = {},
          readOnly = true,
          label = { Text("Source audio BPM") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (state.sourceAudioBpm == null || sourceConfidence != null) {
          Text(
            if (state.sourceAudioBpm == null) {
              "No source tempo estimate."
            } else {
              "Source estimate confidence ${((sourceConfidence ?: 0f) * 100f).roundToInt()}%"
            },
            style = MaterialTheme.typography.caption,
          )
        }
        OutlinedTextField(
          value = generatedBpmText,
          onValueChange = { value ->
            generatedBpmText = value.filter(Char::isDigit)
            generatedBpmText.toIntOrNull()?.let(onGeneratedBpmChanged)
          },
          label = { Text("Generated song BPM") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          enabled = state.spectrogram != null && !state.hasDraftDurationMismatch,
          singleLine = true,
          isError = !isBpmValid,
          modifier = Modifier.fillMaxWidth(),
        )
        Text(
          if (isBpmValid) {
            "Generated tempo does not change reviewed event times."
          } else {
            "Generated song BPM must be from $ANNOTATION_MIN_BPM to $ANNOTATION_MAX_BPM."
          },
          style = MaterialTheme.typography.caption,
          color = if (isBpmValid) MaterialTheme.colors.onSurface else MaterialTheme.colors.error,
        )
        HeroDropdown(
          label = "Playback tracks",
          options = AnnotationPlaybackMode.entries,
          selected = state.playbackMode,
          onSelected = onPlaybackModeChanged,
          optionToText = { mode ->
            when (mode) {
              AnnotationPlaybackMode.AUDIO -> "Audio"
              AnnotationPlaybackMode.GENERATED -> if (usesHumanScorePlayback(state)) "Human score" else "Generated"
              AnnotationPlaybackMode.BOTH -> if (usesHumanScorePlayback(state)) "Audio + human score" else "Both"
            }
          },
        )
        HeroDropdown(
          label = "Playback speed",
          options = AnnotationPlaybackSpeed.entries,
          selected = state.playbackSpeed,
          onSelected = onPlaybackSpeedChanged,
          optionToText = { speed -> "${speed.factor}×" },
        )
        TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("Done") }
      }
    }
  }
}

@Composable
private fun AnnotationTimingDialog(
  event: AnnotationNoteEvent,
  durationMs: Long,
  onDismiss: () -> Unit,
  onApply: (Long, Long) -> Boolean,
) {
  var startText by remember(event.startMs) { mutableStateOf(event.startMs.toString()) }
  var endText by remember(event.endMs) { mutableStateOf(event.endMs.toString()) }
  var errorMessage by remember(event.startMs, event.endMs) { mutableStateOf<String?>(null) }

  Dialog(onDismissRequest = onDismiss) {
    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colors.surface) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("Set event boundaries · 0–$durationMs ms", style = MaterialTheme.typography.h6)
        OutlinedTextField(
          value = startText,
          onValueChange = { startText = it },
          label = { Text("Start (ms)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = endText,
          onValueChange = { endText = it },
          label = { Text("End (ms)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        errorMessage?.let { error -> Text(error, color = MaterialTheme.colors.error) }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
        ) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Button(
            onClick = {
              val startMs = startText.toLongOrNull()
              val endMs = endText.toLongOrNull()
              errorMessage =
                when {
                  startMs == null || endMs == null -> "Enter whole milliseconds for both boundaries."
                  !onApply(startMs, endMs) -> "The range overlaps another event or is outside the recording."
                  else -> {
                    onDismiss()
                    null
                  }
                }
            },
          ) {
            Text("Apply")
          }
        }
      }
    }
  }
}

internal fun annotationPlaybackEnabled(state: AnnotationUiState): Boolean {
  if (state.durationMs <= 0L || state.selectedSong == null || state.isTranscriptionPreparing) return false
  val hasGeneratedPlaybackEvents =
    if (usesHumanScorePlayback(state)) state.humanReferenceEvents.isNotEmpty() else state.notes.isNotEmpty()
  return when (state.playbackMode) {
    AnnotationPlaybackMode.AUDIO -> state.isAudioAvailable && !state.isPreparing
    AnnotationPlaybackMode.GENERATED -> hasGeneratedPlaybackEvents
    AnnotationPlaybackMode.BOTH -> state.isAudioAvailable && !state.isPreparing && hasGeneratedPlaybackEvents
  }
}

private fun usesHumanScorePlayback(state: AnnotationUiState): Boolean =
  !state.isLocalAudioDraft &&
    state.selectedSong?.let { song -> AnnotationTimelineEditor.usesHumanScorePlayback(song.id) } == true

private enum class AnnotationNotePopupPage {
  ACTIONS,
  SHIFT_START,
  SHIFT_END,
}

@Composable
private fun AnnotationTransferDialog(
  initialText: String,
  onDismiss: () -> Unit,
  onCopy: (String) -> Unit,
  onLoad: (String) -> String?,
) {
  var text by remember(initialText) { mutableStateOf(initialText) }
  var copied by remember(initialText) { mutableStateOf(false) }
  var errorMessage by remember(initialText) { mutableStateOf<String?>(null) }

  Dialog(onDismissRequest = onDismiss) {
    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colors.surface) {
      Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 600.dp).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("Save / Load annotations", style = MaterialTheme.typography.h6)
        Text(
          "Copy this text somewhere safe to save your work. Paste saved text here to restore it. Event start and end times are stored in milliseconds.",
          style = MaterialTheme.typography.body2,
        )
        OutlinedTextField(
          value = text,
          onValueChange = {
            text = it
            copied = false
            errorMessage = null
          },
          label = { Text("Annotation text") },
          modifier = Modifier.fillMaxWidth().heightIn(min = 220.dp, max = 360.dp),
          minLines = 8,
        )
        errorMessage?.let { message -> Text(message, color = MaterialTheme.colors.error) }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          TextButton(
            onClick = {
              onCopy(text)
              copied = true
            },
          ) { Text(if (copied) "Copied" else "Copy text") }
          Button(onClick = { errorMessage = onLoad(text) }, enabled = text.isNotBlank()) {
            Text("Load pasted text")
          }
        }
      }
    }
  }
}

@Composable
private fun AnnotationTimelineRow(
  state: AnnotationUiState,
  rowIndex: Int,
  humanReferenceEvents: List<AnnotationNoteEvent>,
  popupEventIndex: Int?,
  popupRowIndex: Int?,
  popupPage: AnnotationNotePopupPage,
  onPopupPageChange: (AnnotationNotePopupPage) -> Unit,
  onDismissNotePopup: () -> Unit,
  onSelectNote: (Int) -> Unit,
  onAddBoundary: (Long) -> Unit,
  onEditNote: (Int) -> Unit,
  onShiftStart: (Int, Int) -> Unit,
  onShiftEnd: (Int, Int) -> Unit,
  windowStartMs: Long? = null,
  windowEndMs: Long? = null,
) {
  val spectrogram = state.spectrogram ?: return
  val defaultRowStartMs = rowIndex * ANNOTATION_TIMELINE_ROW_DURATION_MS
  val rowStartMs = windowStartMs ?: defaultRowStartMs
  val rowEndMs =
    windowEndMs ?: min(defaultRowStartMs + ANNOTATION_TIMELINE_ROW_DURATION_MS, state.durationMs)
  val soundModelRowIndex = (rowStartMs / ANNOTATION_TIMELINE_ROW_DURATION_MS).toInt()
  val soundModelStartMs = soundModelRowIndex * ANNOTATION_TIMELINE_ROW_DURATION_MS
  val soundModelSpectrogram = state.soundModelSpectrograms?.getOrNull(soundModelRowIndex)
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
      { drawComparisonSpectrogramRows(spectrogram, soundModelSpectrogram, rowStartMs, rowEndMs, soundModelStartMs) }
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
    Text(
      "Automatic transcription · top half    Human-validated notation · bottom half",
      style = MaterialTheme.typography.caption,
    )
    BoxWithConstraints(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(160.dp)
          .background(Color.Black, RoundedCornerShape(4.dp))
          .pointerInput(state.notes, state.isAddingBoundary, rowStartMs, rowEndMs) {
            detectTapGestures { tap ->
              if (!annotationTapTargetsGeneratedLane(tap.y, size.height.toFloat())) return@detectTapGestures
              val positionMs = (rowStartMs + tap.x / size.width * (rowEndMs - rowStartMs)).toLong()
              if (state.isAddingBoundary) {
                onAddBoundary(positionMs)
              } else {
                val noteIndex =
                  state.notes.indexOfFirst { event ->
                    positionMs >= event.startMs && positionMs < event.endMs
                  }
                if (noteIndex >= 0) onSelectNote(noteIndex)
              }
            }
          },
    ) {
      val rowWidth = maxWidth
      val laneHeight = maxHeight / 2f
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
        drawAnnotationEvents(
          visibleEvents,
          rowStartMs,
          rowEndMs,
          0f,
          size.height / 2f,
          selectedEventIndex = popupEventIndex.takeIf { popupRowIndex == rowIndex },
        )
        drawAnnotationEvents(visibleHumanEvents, rowStartMs, rowEndMs, size.height / 2f, size.height / 2f)
        drawLine(
          color = Color.White.copy(alpha = 0.6f),
          start = Offset(0f, size.height / 2f),
          end = Offset(size.width, size.height / 2f),
          strokeWidth = 1f,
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
      AnnotationNoteLabels(
        indexedEvents = visibleEvents,
        rowStartMs = rowStartMs,
        rowEndMs = rowEndMs,
        rowWidth = rowWidth,
        laneTop = 0.dp,
        laneHeight = laneHeight,
        showAmbiguity = true,
      )
      AnnotationNoteLabels(
        indexedEvents = visibleHumanEvents,
        rowStartMs = rowStartMs,
        rowEndMs = rowEndMs,
        rowWidth = rowWidth,
        laneTop = laneHeight,
        laneHeight = laneHeight,
        showAmbiguity = false,
      )
      DropdownMenu(
        expanded = popupRowIndex == rowIndex && popupEventIndex != null,
        onDismissRequest = onDismissNotePopup,
      ) {
        val eventIndex = popupEventIndex
        if (eventIndex != null) {
          when (popupPage) {
            AnnotationNotePopupPage.ACTIONS -> {
              DropdownMenuItem(
                onClick = {
                  onEditNote(eventIndex)
                  onDismissNotePopup()
                },
              ) { Text("Edit") }
              DropdownMenuItem(onClick = { onPopupPageChange(AnnotationNotePopupPage.SHIFT_START) }) {
                Text("Shift start")
              }
              DropdownMenuItem(onClick = { onPopupPageChange(AnnotationNotePopupPage.SHIFT_END) }) {
                Text("Shift end")
              }
            }
            AnnotationNotePopupPage.SHIFT_START,
            AnnotationNotePopupPage.SHIFT_END,
            -> {
              val shiftingStart = popupPage == AnnotationNotePopupPage.SHIFT_START
              Text(
                if (shiftingStart) "Shift start · 1/64 note at 80 BPM" else "Shift end · 1/64 note at 80 BPM",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.caption,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                  onClick = {
                    if (shiftingStart) onShiftStart(eventIndex, -1) else onShiftEnd(eventIndex, -1)
                  },
                  modifier =
                    Modifier.semantics(mergeDescendants = true) {
                      contentDescription = "Shift note ${if (shiftingStart) "start" else "end"} earlier by 1/64 note"
                    },
                ) { Text("<") }
                TextButton(
                  onClick = {
                    if (shiftingStart) onShiftStart(eventIndex, 1) else onShiftEnd(eventIndex, 1)
                  },
                  modifier =
                    Modifier.semantics(mergeDescendants = true) {
                      contentDescription = "Shift note ${if (shiftingStart) "start" else "end"} later by 1/64 note"
                    },
                ) { Text(">") }
                TextButton(onClick = { onPopupPageChange(AnnotationNotePopupPage.ACTIONS) }) { Text("Back") }
              }
            }
          }
        }
      }
    }
    Canvas(modifier = Modifier.fillMaxWidth().height(1.dp)) {
      drawPlaybackHead(state.playbackPositionMs, rowStartMs, rowEndMs, size.width, size.height)
    }
    Spacer(Modifier.height(2.dp))
  }
}

private fun DrawScope.drawAnnotationEvents(
  indexedEvents: List<Pair<Int, AnnotationNoteEvent>>,
  rowStartMs: Long,
  rowEndMs: Long,
  laneTop: Float,
  laneHeight: Float,
  selectedEventIndex: Int? = null,
) {
  if (rowEndMs <= rowStartMs) return
  indexedEvents.forEach { indexedEvent ->
    val eventIndex = indexedEvent.first
    val event = indexedEvent.second
    val visibleStart = max(event.startMs, rowStartMs)
    val visibleEnd = min(event.endMs, rowEndMs)
    val startX = ((visibleStart - rowStartMs).toFloat() / (rowEndMs - rowStartMs)) * size.width
    val endX = ((visibleEnd - rowStartMs).toFloat() / (rowEndMs - rowStartMs)) * size.width
    val noteColor = if (event.note == null) Color.White else annotationNoteColor(event)
    val noteTopLeft = Offset(startX, laneTop + 2f)
    val noteSize = Size((endX - startX).coerceAtLeast(1f), (laneHeight - 4f).coerceAtLeast(1f))
    drawRect(
      color = noteColor.copy(alpha = if (eventIndex == selectedEventIndex) 0.32f else 0.18f),
      topLeft = noteTopLeft,
      size = noteSize,
    )
    if (eventIndex == selectedEventIndex) {
      drawRect(
        color = Color.White.copy(alpha = 0.95f),
        topLeft = noteTopLeft,
        size = noteSize,
        style = Stroke(width = 2f),
      )
    }
    if (eventIndex > 0 && event.startMs >= rowStartMs) {
      drawLine(
        color = Color.White.copy(alpha = 0.75f),
        start = Offset(startX, laneTop),
        end = Offset(startX, laneTop + laneHeight),
        strokeWidth = 1.5f,
      )
    }
  }
}

@Composable
private fun AnnotationNoteLabels(
  indexedEvents: List<Pair<Int, AnnotationNoteEvent>>,
  rowStartMs: Long,
  rowEndMs: Long,
  rowWidth: Dp,
  laneTop: Dp,
  laneHeight: Dp,
  showAmbiguity: Boolean,
) {
  if (rowEndMs <= rowStartMs) return
  indexedEvents.forEach { indexedEvent ->
    val event = indexedEvent.second
    val visibleStart = max(event.startMs, rowStartMs)
    val visibleEnd = min(event.endMs, rowEndMs)
    val x = rowWidth * ((visibleStart - rowStartMs).toFloat() / (rowEndMs - rowStartMs))
    val width = rowWidth * ((visibleEnd - visibleStart).toFloat() / (rowEndMs - rowStartMs))
    if (width >= 28.dp) {
      Box(
        modifier = Modifier.offset(x = x, y = laneTop).width(width).height(laneHeight),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text =
            event.note?.let { note ->
              val noteLabel = "${note.note.name} ${note.register.name}"
              val isAmbiguous = (event.acousticPitchEstimate?.pitchTableAlternatives?.size ?: 0) > 1
              if (showAmbiguity && isAmbiguous) {
                "? $noteLabel"
              } else {
                noteLabel
              }
            } ?: "REST",
          modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
          maxLines = 1,
          overflow = TextOverflow.Clip,
          style =
            MaterialTheme.typography.caption.copy(
              shadow = Shadow(color = Color.Black, offset = Offset(1f, 1f), blurRadius = 3f),
            ),
          color = Color.White,
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}

internal fun annotationTapTargetsGeneratedLane(
  y: Float,
  chartHeight: Float,
): Boolean = chartHeight > 0f && y >= 0f && y < chartHeight / 2f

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
  onChooseRest: () -> Unit,
  onDelete: () -> Unit,
) {
  val pitches = remember(length) { ShakuhachiPitchDatabase.getPitchesWithRegister(length) }
  var selectedRegister by remember(currentPitch) { mutableStateOf(currentPitch?.register) }
  val noteOptions =
    remember(pitches, selectedRegister) {
      pitches.filter { pitch -> pitch.register == selectedRegister }.map { pitch -> pitch.note }
    }
  var preferredNote by remember(currentPitch) { mutableStateOf(currentPitch?.note) }
  val selectedNote = preferredNote?.takeIf { it in noteOptions } ?: noteOptions.firstOrNull()

  Dialog(onDismissRequest = onDismiss) {
    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colors.surface) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Change note", style = MaterialTheme.typography.h6)
        HeroDropdown(
          label = "Register",
          options = ShakuhachiRegister.entries + listOf(null),
          selected = selectedRegister,
          onSelected = { register -> selectedRegister = register },
          optionToText = { register -> register?.name ?: "Rest" },
        )
        if (selectedNote != null) {
          HeroDropdown(
            label = "Note",
            options = noteOptions,
            selected = selectedNote,
            onSelected = { note -> preferredNote = note },
            optionToText = { note -> note.name },
          )
        }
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
          Button(
            onClick = {
              val register = selectedRegister
              if (register == null) {
                onChooseRest()
              } else if (selectedNote != null) {
                onChoose(selectedNote, register)
              }
            },
            enabled = selectedRegister == null || selectedNote != null,
          ) { Text("Apply") }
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
  generatedStartMs: Long,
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
    val relativeTimeMs = (frame * audioHopMs - generatedStartMs).coerceAtLeast(0.0)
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
