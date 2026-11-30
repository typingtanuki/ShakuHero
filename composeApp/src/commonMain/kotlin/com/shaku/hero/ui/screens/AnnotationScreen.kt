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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Button
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Slider
import androidx.compose.material.Surface
import androidx.compose.material.Tab
import androidx.compose.material.TabRow
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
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
import androidx.compose.ui.semantics.selected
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
import com.shaku.hero.data.AnnotationReviewDecision
import com.shaku.hero.data.AudioAnnotationDraft
import com.shaku.hero.data.AudioChannelSelection
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.SongNoteFilterSummary
import com.shaku.hero.data.matchesSearchQuery
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import com.shaku.hero.ui.components.HeroDropdown
import com.shaku.hero.ui.components.HoverTooltip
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
import com.shaku.hero.viewmodel.AnnotationReviewFlag
import com.shaku.hero.viewmodel.AnnotationReviewTriage
import com.shaku.hero.viewmodel.AnnotationSpectrogramSource
import com.shaku.hero.viewmodel.AnnotationTextCodec
import com.shaku.hero.viewmodel.AnnotationTimelineEditor
import com.shaku.hero.viewmodel.AnnotationUiState
import com.shaku.hero.viewmodel.AnnotationViewModel
import com.shaku.hero.viewmodel.DifficultyFilters
import com.shaku.hero.viewmodel.HeroUiState
import com.shaku.hero.viewmodel.annotationReviewQueueEventIndices
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import kotlin.math.ceil
import kotlin.math.floor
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

private val annotationSpectrogramHeight = 320.dp

private data class AnnotationNotePopup(
  val eventIndex: Int,
  val positionMs: Long,
)

private fun formatDraftUpdatedDate(timestampMs: Long): String {
  // Convert Unix days to a UTC date without a platform-specific time API.
  val truncatedUnixDays = timestampMs / 86_400_000L
  val unixDays = if (timestampMs < 0L && timestampMs % 86_400_000L != 0L) truncatedUnixDays - 1L else truncatedUnixDays
  val shiftedDays = unixDays + 719_468L
  val era = if (shiftedDays >= 0) shiftedDays / 146_097L else (shiftedDays - 146_096L) / 146_097L
  val dayOfEra = shiftedDays - era * 146_097L
  val yearOfEra = (dayOfEra - dayOfEra / 1_460L + dayOfEra / 36_524L - dayOfEra / 146_096L) / 365L
  var year = yearOfEra + era * 400L
  val dayOfYear = dayOfEra - (365L * yearOfEra + yearOfEra / 4L - yearOfEra / 100L)
  val monthPart = (5L * dayOfYear + 2L) / 153L
  val day = dayOfYear - (153L * monthPart + 2L) / 5L + 1L
  val month = monthPart + if (monthPart < 10L) 3L else -9L
  if (month <= 2L) year += 1L
  return "${year.toString().padStart(4, '0')}-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"
}

private fun draftReviewSummary(draft: AudioAnnotationDraft): String =
  "${draft.reviewedEvents.count { event -> event.reviewDecision != null }} of ${draft.reviewedEvents.size} events reviewed"

@Composable
internal fun AnnotationSongSelectionScreen(
  onBack: () -> Unit,
  onSelectSong: (ShakuhachiSong) -> Unit,
  onResumeDraft: (String) -> Unit,
  viewModel: AnnotationViewModel = koinViewModel(),
) {
  val state by viewModel.uiState.collectAsState()
  val savedDrafts = remember(viewModel) { viewModel.savedDrafts() }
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
    if (savedDrafts.isNotEmpty()) {
      Text("Saved audio drafts", style = MaterialTheme.typography.subtitle1)
      LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        items(savedDrafts, key = { draft -> draft.id }) { draft ->
          Button(onClick = { onResumeDraft(draft.id) }, modifier = Modifier.fillMaxWidth()) {
            Column {
              Text(draft.title, maxLines = 1)
              Text(
                "Updated ${formatDraftUpdatedDate(draft.updatedAtEpochMs)} · ${draftReviewSummary(draft)}",
                style = MaterialTheme.typography.caption,
              )
            }
          }
        }
      }
    }
    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
  val canEditTimeline =
    !state.isTranscriptionPreparing && !state.hasDraftDurationMismatch
  var editingNoteIndex by remember { mutableStateOf<Int?>(null) }
  var editingTimingIndex by remember { mutableStateOf<Int?>(null) }
  var isTimelineFocused by remember(state.selectedSong?.id) { mutableStateOf(false) }
  var notePopup by remember(state.selectedSong?.id) { mutableStateOf<AnnotationNotePopup?>(null) }
  var popupPage by remember { mutableStateOf(AnnotationNotePopupPage.ACTIONS) }
  var showReport by remember { mutableStateOf(false) }
  var showPlaybackSettings by remember { mutableStateOf(false) }
  var showAnnotationTransfer by remember { mutableStateOf(false) }
  var showReviewQueue by remember(state.selectedSong?.id) { mutableStateOf(false) }
  var controlsExpanded by rememberSaveable { mutableStateOf(true) }
  val controlsScrollState = rememberScrollState()
  val timelineListState = rememberLazyListState()
  val selectedEventIndex = (state.selectedEventIndex ?: 0).coerceIn(0, (state.notes.size - 1).coerceAtLeast(0))
  val selectedEvent = state.notes.getOrNull(selectedEventIndex)
  val reviewFlags = remember(state.notes, state.pitchContour) { AnnotationReviewTriage.prioritize(state.notes, state.pitchContour) }
  val selectTimelineEvent = viewModel::selectEvent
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
  Column(
    modifier = Modifier.fillMaxSize().padding(8.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    PageHeader(
      title = state.selectedSong?.title ?: "Audio annotation",
      onBack = {
        coroutineScope.launch {
          if (viewModel.flushDraft()) onBack()
        }
      },
      backDescription = "Back from audio annotation",
      actions = {
        val playbackAction = if (state.isPlaying) "Pause" else "Play"
        HoverTooltip(playbackAction) {
          IconButton(
            onClick = viewModel::togglePlayback,
            enabled = state.isPlaying || annotationPlaybackEnabled(state),
          ) {
            Icon(if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = playbackAction)
          }
        }
        HoverTooltip("Stop") {
          IconButton(onClick = viewModel::stopPlayback, enabled = state.playbackPositionMs > 0L || state.isPlaying) {
            Icon(Icons.Filled.Stop, contentDescription = "Stop")
          }
        }
        HoverTooltip("Playback settings") {
          IconButton(onClick = { showPlaybackSettings = true }, enabled = state.selectedSong != null) {
            Icon(Icons.Filled.Settings, contentDescription = "Playback settings")
          }
        }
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
    val pendingLength = state.pendingShakuhachiLength
    val preparationStatus =
      when (state.analysisStage) {
        AnnotationAnalysisStage.DECODING -> "Decoding recording…"
        AnnotationAnalysisStage.PREPROCESSING -> "Filtering and normalizing imported audio…"
        AnnotationAnalysisStage.TRANSCRIBING -> "Transcribing notes and estimating source tempo…"
        AnnotationAnalysisStage.BUILDING_TIMELINE -> if (state.isSpectrogramPreparing) null else "Building annotation timeline…"
        null ->
          when {
            state.status != null -> state.status
            state.isPreparing -> "Opening source audio for playback…"
            pendingLength != null -> "Transcribing at ${pendingLength.value} shaku…"
            else -> null
          }
      }
    if (preparationStatus != null) {
      Text(preparationStatus, style = MaterialTheme.typography.caption)
    }

    if (state.lengthIsAmbiguous && state.lengthCandidates.isNotEmpty()) {
      val candidateLengths = state.lengthCandidates.joinToString(", ") { length -> "${length.value} shaku" }
      Text(
        "The analysis could not distinguish these flute lengths: $candidateLengths. " +
          "Current selection: ${state.shakuhachiLength.value} shaku.",
        style = MaterialTheme.typography.caption,
      )
    }
    if (state.isSpectrogramPreparing) {
      Text(
        "Generating audio spectrogram · ${(state.spectrogramGenerationProgress * 100f).roundToInt()}%",
        style = MaterialTheme.typography.caption,
      )
      LinearProgressIndicator(progress = state.spectrogramGenerationProgress, modifier = Modifier.fillMaxWidth())
    }

    val preparationReport = state.audioPreparationReport
    if (state.isLocalAudioDraft && state.spectrogram != null && preparationReport != null) {
      Text(
        "Preparation: ${preparationReport.profile.cliValue} · ${preparationReport.sourceSampleCount} source samples " +
          "at ${preparationReport.sourceSampleRate} Hz · blanks ${preparationReport.leadingBlankMs} ms / " +
          "${preparationReport.trailingBlankMs} ms · gain ${preparationReport.normalizationGain}x",
        style = MaterialTheme.typography.caption,
      )
      Text(
        "Filtering and channel selection affect analysis, not original-audio playback.",
        style = MaterialTheme.typography.caption,
      )
      if (state.audioChannelCount >= 2) {
        Text("Analysis channel", style = MaterialTheme.typography.caption)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          AudioChannelSelection.entries.forEach { selection ->
            TextButton(
              onClick = { viewModel.setAudioChannelSelection(selection) },
              enabled =
                state.canChangeAudioChannel &&
                  state.analysisStage == null &&
                  !state.isTranscriptionPreparing &&
                  !state.isSpectrogramPreparing &&
                  state.audioChannelSelection != selection,
              modifier = Modifier.semantics { selected = state.audioChannelSelection == selection },
            ) {
              Text(
                when (selection) {
                  AudioChannelSelection.MIX -> "Mix"
                  AudioChannelSelection.LEFT -> "Left"
                  AudioChannelSelection.RIGHT -> "Right"
                },
              )
            }
          }
        }
        val selectedChannelName =
          when (state.audioChannelSelection) {
            AudioChannelSelection.MIX -> "Mix"
            AudioChannelSelection.LEFT -> "Left"
            AudioChannelSelection.RIGHT -> "Right"
          }
        Text(
          "Current analysis channel: $selectedChannelName",
          style = MaterialTheme.typography.caption,
        )
        if (!state.canChangeAudioChannel) {
          Text(
            "Channel selection is locked after notation edits; reimport the source to analyze another channel.",
            style = MaterialTheme.typography.caption,
          )
        }
      }

      FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        TextButton(
          onClick = { viewModel.setSpectrogramSource(AnnotationSpectrogramSource.ORIGINAL) },
          enabled =
            !state.isSpectrogramPreparing &&
              !state.isTranscriptionPreparing &&
              state.spectrogramSource != AnnotationSpectrogramSource.ORIGINAL,
          modifier = Modifier.semantics { selected = state.spectrogramSource == AnnotationSpectrogramSource.ORIGINAL },
        ) {
          Text("Original source")
        }
        TextButton(
          onClick = { viewModel.setSpectrogramSource(AnnotationSpectrogramSource.CONDITIONED) },
          enabled =
            !state.isSpectrogramPreparing &&
              !state.isTranscriptionPreparing &&
              state.spectrogramSource != AnnotationSpectrogramSource.CONDITIONED,
          modifier = Modifier.semantics { selected = state.spectrogramSource == AnnotationSpectrogramSource.CONDITIONED },
        ) {
          Text("Conditioned analysis")
        }
      }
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
              if (constraints.hasBoundedHeight) {
                val remaining = constraints.maxHeight - annotationSpectrogramHeight.roundToPx() - 6.dp.roundToPx()
                constraints.copy(maxHeight = remaining.coerceIn(constraints.maxHeight / 3, constraints.maxHeight * 3 / 5))
              } else {
                constraints
              }
            val panel = measurable.measure(panelConstraints)
            layout(panel.width, panel.height) { panel.placeRelative(0, 0) }
          },
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(controlsScrollState),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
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
                onClick = { showReviewQueue = true },
                enabled = state.notes.isNotEmpty() && !state.isTranscriptionPreparing && !state.hasDraftDurationMismatch,
              ) {
                val pendingReviewCount = reviewFlags.count { flag -> state.notes[flag.eventIndex].reviewDecision == null }
                Text("Review queue ($pendingReviewCount)")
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
                onClick = { isTimelineFocused = !isTimelineFocused },
                enabled = state.spectrogram != null,
              ) {
                Text(if (isTimelineFocused) "Full timeline" else "Focus")
              }
              TextButton(
                onClick = { editingNoteIndex = selectedEventIndex },
                enabled = canEditTimeline,
                modifier =
                  Modifier.semantics(mergeDescendants = true) {
                    contentDescription = "Edit $selectedEventDescription"
                  },
              ) {
                Text("Edit pitch")
              }
              TextButton(
                onClick = { editingTimingIndex = selectedEventIndex },
                enabled = canEditTimeline,
              ) {
                Text("Time (ms)")
              }
              TextButton(
                onClick = { viewModel.markEventAsRest(selectedEventIndex) },
                enabled =
                  selectedEvent.note != null &&
                    canEditTimeline,
              ) {
                Text("Rest")
              }
              TextButton(
                onClick = {
                  val midpointMs = selectedEvent.startMs + (selectedEvent.endMs - selectedEvent.startMs) / 2L
                  if (viewModel.addBoundary(midpointMs)) selectTimelineEvent(selectedEventIndex + 1)
                },
                enabled =
                  canEditTimeline &&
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
                  canEditTimeline &&
                    AnnotationTimelineEditor.canSplitAt(state.notes, selectedEventIndex, state.playbackPositionMs),
              ) {
                Text("Split at playhead")
              }
              TextButton(
                onClick = {
                  if (viewModel.removeBoundary(selectedEventIndex)) selectTimelineEvent((selectedEventIndex - 1).coerceAtLeast(0))
                },
                enabled = canEditTimeline && selectedEventIndex > 0,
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(formatTime(state.playbackPositionMs))
              Slider(
                value = state.playbackPositionMs.toFloat().coerceIn(0f, state.durationMs.toFloat()),
                onValueChange = { viewModel.seekTo(it.toLong()) },
                valueRange = 0f..state.durationMs.toFloat(),
                enabled = annotationSeekingEnabled(state),
                modifier =
                  Modifier.weight(1f).semantics {
                    contentDescription = "Seek annotation position"
                  },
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
                  Text("Generating harmonic-model spectrograms", style = MaterialTheme.typography.caption)
                  Text("${(state.soundModelGenerationProgress * 100f).roundToInt()}%", style = MaterialTheme.typography.caption)
                }
                LinearProgressIndicator(
                  progress = state.soundModelGenerationProgress,
                  modifier = Modifier.fillMaxWidth(),
                )
              }
            }
            state.soundModelError?.let { error -> Text("Harmonic-model spectrogram unavailable: $error") }
          }
        }
      }
    }
    val spectrogram = state.spectrogram
    if (state.durationMs > 0L && spectrogram != null) {
      val focusedNote = selectedEvent.takeIf { isTimelineFocused }
      val windowStartMs = focusedNote?.let { (it.startMs - 1_500L).coerceAtLeast(0L) } ?: 0L
      val windowEndMs = focusedNote?.let { (it.endMs + 1_500L).coerceAtMost(state.durationMs) } ?: state.durationMs
      val firstTile = (windowStartMs / ANNOTATION_TIMELINE_ROW_DURATION_MS).toInt()
      val lastTile = ((windowEndMs - 1) / ANNOTATION_TIMELINE_ROW_DURATION_MS).toInt()
      val viewportDurationMs =
        if (focusedNote != null) windowEndMs - windowStartMs else min(windowEndMs, ANNOTATION_TIMELINE_ROW_DURATION_MS)
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Red: recording only · blue: harmonic model only · green: both", style = MaterialTheme.typography.caption)
        Text("Visual reference only; generated playback uses a separate guide-tone generator.", style = MaterialTheme.typography.caption)
      }
      BoxWithConstraints(
        modifier = Modifier.weight(1f, fill = false).fillMaxWidth().height(annotationSpectrogramHeight),
      ) {
        val viewportWidth = maxWidth
        LaunchedEffect(focusedNote != null, selectedEvent?.startMs, state.selectedSong?.id) {
          val event = selectedEvent ?: return@LaunchedEffect
          if (focusedNote != null) {
            timelineListState.scrollToItem(0)
          } else if (notePopup == null) {
            val tile = (event.startMs / ANNOTATION_TIMELINE_ROW_DURATION_MS).toInt().coerceIn(firstTile, lastTile)
            val index = tile - firstTile
            val layout = timelineListState.layoutInfo
            val item = layout.visibleItemsInfo.firstOrNull { it.index == index }
            val tileOffsetMs = event.startMs - tile * ANNOTATION_TIMELINE_ROW_DURATION_MS
            val eventOffset = layout.viewportSize.width * (tileOffsetMs.toFloat() / viewportDurationMs)
            val eventX = item?.let { it.offset + eventOffset }
            if (eventX == null || eventX < layout.viewportStartOffset || eventX >= layout.viewportEndOffset) {
              timelineListState.animateScrollToItem(index)
            }
          }
        }
        LazyRow(
          state = timelineListState,
          modifier = Modifier.fillMaxSize().semantics { contentDescription = "Annotation timeline" },
        ) {
          items(lastTile - firstTile + 1, key = { firstTile + it }) { index ->
            val tile = firstTile + index
            val tileStartMs = tile * ANNOTATION_TIMELINE_ROW_DURATION_MS
            val startMs = max(tileStartMs, windowStartMs)
            val endMs = min(tileStartMs + ANNOTATION_TIMELINE_ROW_DURATION_MS, windowEndMs)
            val tileWidth = viewportWidth * ((endMs - startMs).toFloat() / viewportDurationMs)
            AnnotationSpectrogramTile(
              modifier = Modifier.width(tileWidth.coerceAtLeast(1.dp)).fillMaxHeight(),
              state = state,
              spectrogram = spectrogram,
              tileIndex = tile,
              rowStartMs = startMs,
              rowEndMs = endMs,
              selectedEventIndex = selectedEventIndex,
              notePopup = notePopup?.takeIf { it.positionMs >= startMs && it.positionMs < endMs },
              popupPage = popupPage,
              onPopupPageChange = { popupPage = it },
              onDismissNotePopup = { notePopup = null },
              onSelectNote = { eventIndex, positionMs ->
                notePopup = AnnotationNotePopup(eventIndex, positionMs)
                popupPage = AnnotationNotePopupPage.ACTIONS
                selectTimelineEvent(eventIndex)
              },
              onEditNote = { eventIndex ->
                if (canEditTimeline) editingNoteIndex = eventIndex
              },
              onShiftStart = { eventIndex, direction ->
                if (canEditTimeline) viewModel.shiftNoteStart(eventIndex, direction)
              },
              onShiftEnd = { eventIndex, direction ->
                if (canEditTimeline) viewModel.shiftNoteEnd(eventIndex, direction)
              },
            )
          }
        }
      }
    }
  }

  if (showReviewQueue) {
    AnnotationReviewQueueDialog(
      notes = state.notes,
      flags = reviewFlags,
      canEdit = canEditTimeline,
      canPlay = { mode -> annotationPlaybackEnabled(state.copy(playbackMode = mode)) },
      playbackMode = state.playbackMode,
      onDismiss = { showReviewQueue = false },
      onOpenEvent = { index ->
        selectTimelineEvent(index)
        showReviewQueue = false
      },
      onPlaySpan = { index, mode ->
        viewModel.setPlaybackMode(mode)
        viewModel.playSelectedEventWithContext(index)
      },
      onEditPitch = { index ->
        showReviewQueue = false
        editingNoteIndex = index
      },
      onEditTiming = { index ->
        showReviewQueue = false
        editingTimingIndex = index
      },
      onReviewDecision = { index, decision -> viewModel.setReviewDecision(index, decision) },
    )
  }
  if (showPlaybackSettings) {
    AnnotationPlaybackDialog(
      state = state,
      onGeneratedBpmChanged = viewModel::setGeneratedSongBpm,
      onPlaybackModeChanged = viewModel::setPlaybackMode,
      onPlaybackSpeedChanged = viewModel::setPlaybackSpeed,
      onShakuhachiLengthChanged = viewModel::setShakuhachiLength,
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
    val timelineText =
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
    val reviewBackupText =
      remember(
        song?.id,
        state.durationMs,
        state.notes,
        state.draftSourceFingerprint,
        state.isLocalAudioDraft,
        state.hasDraftDurationMismatch,
        state.isTranscriptionPreparing,
        state.shakuhachiLength,
        state.generatedSongBpm,
        state.sourceAudioBpm,
        state.sourceTempoConfidence,
        state.pitchContour,
      ) { viewModel.exportReviewBackup().orEmpty() }
    AnnotationTransferDialog(
      initialTimelineText = timelineText,
      initialReviewBackupText = reviewBackupText,
      onDismiss = { showAnnotationTransfer = false },
      onCopy = { text -> coroutineScope.launch { clipboard.setClipEntry(text.toClipEntry()) } },
      onLoadTimeline = { text ->
        val error = viewModel.loadAnnotations(text)
        if (error == null) showAnnotationTransfer = false
        error
      },
      onLoadReviewBackup = { text ->
        val error = viewModel.loadReviewBackup(text)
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
  onShakuhachiLengthChanged: (ShakuhachiLength) -> Unit,
  onDismiss: () -> Unit,
) {
  var generatedBpmText by remember(state.generatedSongBpm) { mutableStateOf(state.generatedSongBpm.toString()) }
  val isBpmValid = generatedBpmText.toIntOrNull()?.let { it in ANNOTATION_MIN_BPM..ANNOTATION_MAX_BPM } == true
  val sourceConfidence = state.sourceTempoConfidence
  val hasHumanNotation = state.humanReferenceEvents.isNotEmpty()
  val playbackModes =
    remember(hasHumanNotation) {
      AnnotationPlaybackMode.entries.filter { mode -> !mode.includesHumanNotation || hasHumanNotation }
    }
  Dialog(onDismissRequest = onDismiss) {
    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colors.surface) {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("Playback", style = MaterialTheme.typography.h6)
        if (state.spectrogram != null && !state.hasDraftDurationMismatch) {
          HeroDropdown(
            label = "Shakuhachi length",
            options = ShakuhachiPitchDatabase.getAllLengths(),
            selected = state.pendingShakuhachiLength ?: state.shakuhachiLength,
            onSelected = onShakuhachiLengthChanged,
            optionToText = { length -> "${length.value} shaku" },
          )
        }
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
          options = playbackModes,
          selected = state.playbackMode,
          onSelected = onPlaybackModeChanged,
          optionToText = { mode -> annotationPlaybackModeLabel(mode) },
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
  if (state.playbackMode.includesAudio && (!state.isAudioAvailable || state.isPreparing)) return false
  if (state.playbackMode.includesTone && state.analysisStage != null) return false
  val events = if (state.playbackMode.includesHumanNotation) state.humanReferenceEvents else state.notes
  return !state.playbackMode.includesTone || events.isNotEmpty()
}

internal fun annotationSeekingEnabled(state: AnnotationUiState): Boolean {
  if (state.durationMs <= 0L || state.selectedSong == null) return false
  if (state.playbackMode.includesAudio) return state.isAudioAvailable && !state.isPreparing
  if (state.isTranscriptionPreparing || state.analysisStage != null) return false
  val events = if (state.playbackMode.includesHumanNotation) state.humanReferenceEvents else state.notes
  return state.playbackMode.includesTone && events.isNotEmpty()
}

private fun annotationPlaybackModeLabel(mode: AnnotationPlaybackMode): String =
  when (mode) {
    AnnotationPlaybackMode.AUDIO -> "Audio only"
    AnnotationPlaybackMode.GENERATED -> "Generated only"
    AnnotationPlaybackMode.HUMAN -> "Human notation only"
    AnnotationPlaybackMode.AUDIO_GENERATED -> "Audio + generated"
    AnnotationPlaybackMode.AUDIO_HUMAN -> "Audio + human"
  }

private enum class AnnotationNotePopupPage {
  ACTIONS,
  SHIFT_START,
  SHIFT_END,
}

@Composable
private fun AnnotationTransferDialog(
  initialTimelineText: String,
  initialReviewBackupText: String,
  onDismiss: () -> Unit,
  onCopy: (String) -> Unit,
  onLoadTimeline: (String) -> String?,
  onLoadReviewBackup: (String) -> String?,
) {
  var isReviewBackup by remember { mutableStateOf(false) }
  var timelineText by remember(initialTimelineText) { mutableStateOf(initialTimelineText) }
  var reviewBackupText by remember(initialReviewBackupText) { mutableStateOf(initialReviewBackupText) }
  val text = if (isReviewBackup) reviewBackupText else timelineText
  var copied by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }
  val reviewBackupAvailable = initialReviewBackupText.isNotBlank()

  Dialog(onDismissRequest = onDismiss) {
    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colors.surface) {
      Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 600.dp).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("Annotation transfer", style = MaterialTheme.typography.h6)
        TabRow(selectedTabIndex = if (isReviewBackup) 1 else 0) {
          Tab(
            selected = !isReviewBackup,
            onClick = {
              isReviewBackup = false
              copied = false
              errorMessage = null
            },
            text = { Text("Timeline only") },
          )
          Tab(
            selected = isReviewBackup,
            onClick = {
              isReviewBackup = true
              copied = false
              errorMessage = null
            },
            enabled = reviewBackupAvailable,
            text = { Text("Review backup") },
          )
        }
        Text(
          if (isReviewBackup) {
            "Full review backup: generated and reviewed events, decisions, dynamics, acoustic evidence, and source fingerprint. Restore only with the same audio file."
          } else {
            "Timeline only: note and rest timing and pitches. Does not include generated events, review decisions, dynamics, or acoustic evidence."
          },
          style = MaterialTheme.typography.body2,
        )
        OutlinedTextField(
          value = text,
          onValueChange = { updatedText ->
            if (isReviewBackup) {
              reviewBackupText = updatedText
            } else {
              timelineText = updatedText
            }
            copied = false
            errorMessage = null
          },
          label = { Text(if (isReviewBackup) "Review backup text" else "Timeline-only text") },
          modifier = Modifier.fillMaxWidth().heightIn(min = 220.dp, max = 280.dp),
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
            enabled = text.isNotBlank(),
          ) {
            Text(
              if (copied) {
                "Copied"
              } else if (isReviewBackup) {
                "Copy backup"
              } else {
                "Copy timeline"
              },
            )
          }
          Button(
            onClick = {
              errorMessage = if (isReviewBackup) onLoadReviewBackup(text) else onLoadTimeline(text)
            },
            enabled = text.isNotBlank(),
          ) {
            Text(if (isReviewBackup) "Restore backup" else "Load timeline")
          }
        }
      }
    }
  }
}

@Composable
private fun AnnotationSpectrogramTile(
  modifier: Modifier,
  state: AnnotationUiState,
  spectrogram: SpectrogramData,
  tileIndex: Int,
  rowStartMs: Long,
  rowEndMs: Long,
  selectedEventIndex: Int,
  notePopup: AnnotationNotePopup?,
  popupPage: AnnotationNotePopupPage,
  onPopupPageChange: (AnnotationNotePopupPage) -> Unit,
  onDismissNotePopup: () -> Unit,
  onSelectNote: (Int, Long) -> Unit,
  onEditNote: (Int) -> Unit,
  onShiftStart: (Int, Int) -> Unit,
  onShiftEnd: (Int, Int) -> Unit,
) {
  val soundModelStartMs = tileIndex * ANNOTATION_TIMELINE_ROW_DURATION_MS
  val soundModelSpectrogram = state.soundModelSpectrograms?.getOrNull(tileIndex)
  val visibleEvents =
    remember(state.notes, rowStartMs, rowEndMs) {
      state.notes.mapIndexedNotNull { index, event ->
        if (event.endMs <= rowStartMs || event.startMs >= rowEndMs) null else index to event
      }
    }
  val visibleHumanEvents =
    remember(state.humanReferenceEvents, rowStartMs, rowEndMs) {
      state.humanReferenceEvents.mapIndexedNotNull { index, event ->
        if (event.endMs <= rowStartMs || event.startMs >= rowEndMs) null else index to event
      }
    }
  val visiblePitchContour =
    remember(state.pitchContour, rowStartMs, rowEndMs) {
      state.pitchContour.filter { point ->
        point.timeMs >= rowStartMs.toDouble() - 25.0 && point.timeMs <= rowEndMs.toDouble() + 25.0
      }
    }
  val generatedBandIndices =
    remember(spectrogram, soundModelSpectrogram) {
      soundModelSpectrogram?.let { generated -> comparisonBandIndices(spectrogram, generated) }
    }
  val drawComparisonSpectrogram: DrawScope.() -> Unit =
    remember(spectrogram, soundModelSpectrogram, generatedBandIndices, rowStartMs, rowEndMs) {
      {
        drawComparisonSpectrogramRows(
          spectrogram,
          soundModelSpectrogram,
          generatedBandIndices,
          rowStartMs,
          rowEndMs,
          soundModelStartMs,
        )
      }
    }

  val pitchContourColor = MaterialTheme.colors.secondary

  val selectNote by rememberUpdatedState(onSelectNote)
  BoxWithConstraints(
    modifier =
      modifier
        .clipToBounds()
        .background(Color.Black)
        .pointerInput(visibleEvents, rowStartMs, rowEndMs) {
          detectTapGestures { tap ->
            if (!annotationTapTargetsGeneratedLane(tap.y, size.height.toFloat())) return@detectTapGestures
            val positionMs = (rowStartMs + tap.x / size.width * (rowEndMs - rowStartMs)).toLong()
            val event = visibleEvents.firstOrNull { positionMs >= it.second.startMs && positionMs < it.second.endMs }
            if (event != null) selectNote(event.first, positionMs)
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
      drawAnnotationEvents(visibleEvents, rowStartMs, rowEndMs, 0f, size.height / 2f, selectedEventIndex)
      drawAnnotationEvents(visibleHumanEvents, rowStartMs, rowEndMs, size.height / 2f, size.height / 2f)
      drawLine(
        color = Color.White.copy(alpha = 0.6f),
        start = Offset(0f, size.height / 2f),
        end = Offset(size.width, size.height / 2f),
        strokeWidth = 1f,
      )
      drawPlaybackHead(state.playbackPositionMs, rowStartMs, rowEndMs, size.width, size.height)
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
    if (notePopup != null) {
      val anchorX = rowWidth * ((notePopup.positionMs - rowStartMs).toFloat() / (rowEndMs - rowStartMs))
      Box(Modifier.offset(x = anchorX, y = laneHeight / 2f)) {
        AnnotationNoteActionsMenu(
          page = popupPage,
          onPageChange = onPopupPageChange,
          onDismiss = onDismissNotePopup,
          onEdit = { onEditNote(notePopup.eventIndex) },
          onShiftStart = { onShiftStart(notePopup.eventIndex, it) },
          onShiftEnd = { onShiftEnd(notePopup.eventIndex, it) },
        )
      }
    }
  }
}

@Composable
private fun AnnotationNoteActionsMenu(
  page: AnnotationNotePopupPage,
  onPageChange: (AnnotationNotePopupPage) -> Unit,
  onDismiss: () -> Unit,
  onEdit: () -> Unit,
  onShiftStart: (Int) -> Unit,
  onShiftEnd: (Int) -> Unit,
) {
  DropdownMenu(expanded = true, onDismissRequest = onDismiss) {
    when (page) {
      AnnotationNotePopupPage.ACTIONS -> {
        DropdownMenuItem(
          onClick = {
            onEdit()
            onDismiss()
          },
        ) { Text("Edit") }
        DropdownMenuItem(onClick = { onPageChange(AnnotationNotePopupPage.SHIFT_START) }) {
          Text("Shift start")
        }
        DropdownMenuItem(onClick = { onPageChange(AnnotationNotePopupPage.SHIFT_END) }) {
          Text("Shift end")
        }
      }
      AnnotationNotePopupPage.SHIFT_START, AnnotationNotePopupPage.SHIFT_END -> {
        val shiftingStart = page == AnnotationNotePopupPage.SHIFT_START
        val shift = if (shiftingStart) onShiftStart else onShiftEnd
        val boundary = if (shiftingStart) "start" else "end"
        Text(
          "Shift $boundary · 1/64 note at 80 BPM",
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
          style = MaterialTheme.typography.caption,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          TextButton(
            onClick = { shift(-1) },
            modifier =
              Modifier.semantics(mergeDescendants = true) {
                contentDescription = "Shift note $boundary earlier by 1/64 note"
              },
          ) { Text("<") }
          TextButton(
            onClick = { shift(1) },
            modifier =
              Modifier.semantics(mergeDescendants = true) {
                contentDescription = "Shift note $boundary later by 1/64 note"
              },
          ) { Text(">") }
          TextButton(onClick = { onPageChange(AnnotationNotePopupPage.ACTIONS) }) { Text("Back") }
        }
      }
    }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnnotationReviewQueueDialog(
  notes: List<AnnotationNoteEvent>,
  flags: List<AnnotationReviewFlag>,
  canEdit: Boolean,
  canPlay: (AnnotationPlaybackMode) -> Boolean,
  playbackMode: AnnotationPlaybackMode,
  onDismiss: () -> Unit,
  onOpenEvent: (Int) -> Unit,
  onPlaySpan: (Int, AnnotationPlaybackMode) -> Unit,
  onEditPitch: (Int) -> Unit,
  onEditTiming: (Int) -> Unit,
  onReviewDecision: (Int, AnnotationReviewDecision?) -> Unit,
) {
  var showAllEvents by remember { mutableStateOf(false) }
  val flagsByIndex = remember(flags) { flags.associateBy { flag -> flag.eventIndex } }
  val visibleIndices = remember(notes, flags, showAllEvents) { annotationReviewQueueEventIndices(notes, flags, showAllEvents) }

  Dialog(onDismissRequest = onDismiss) {
    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colors.surface) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("Audio review queue", style = MaterialTheme.typography.h6)
        Text(
          "Ordered by heuristic evidence, not estimated accuracy. Unflagged events are not confirmed correct.",
          style = MaterialTheme.typography.caption,
        )
        Text("Playback mode: ${annotationPlaybackModeLabel(playbackMode)}", style = MaterialTheme.typography.caption)
        TextButton(onClick = { showAllEvents = !showAllEvents }) {
          Text(if (showAllEvents) "Show flagged items only" else "Show every event")
        }
        Box(modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (visibleIndices.isEmpty()) {
              Text("No pending flagged spans. Review every event to inspect unflagged spans.")
            }
            visibleIndices.forEach { eventIndex ->
              val event = notes[eventIndex]
              val flag = flagsByIndex[eventIndex]
              val noteDescription = event.note?.let { note -> "${note.register.name} ${note.note.name}" } ?: "REST"
              Column(
                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colors.background, RoundedCornerShape(6.dp)).padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text("Event ${eventIndex + 1} · ${event.startMs}–${event.endMs} ms · $noteDescription")
                if (flag == null) {
                  Text(
                    "No current heuristic flag; this span remains available for manual review.",
                    style = MaterialTheme.typography.caption,
                  )
                } else {
                  Text(
                    flag.reasons.joinToString(" · ") { reason -> reason.title },
                    style = MaterialTheme.typography.subtitle2,
                  )
                  flag.evidence.forEach { detail -> Text(detail, style = MaterialTheme.typography.caption) }
                }
                event.acousticPitchEstimate?.let { estimate ->
                  Text("Selected acoustic F0 median: ${estimate.medianFrequencyHz} Hz", style = MaterialTheme.typography.caption)
                  val alternatives = estimate.pitchTableAlternatives
                  if (alternatives.size > 1) {
                    val identities = alternatives.joinToString { alternative -> "${alternative.note.name} ${alternative.register.name}" }
                    Text("Pitch-table identities within 5 cents: $identities", style = MaterialTheme.typography.caption)
                    Text("These are notation-table matches, not separate acoustic F0 hypotheses.", style = MaterialTheme.typography.caption)
                  }
                }
                Text(
                  when (event.reviewDecision) {
                    null -> "Pending review"
                    AnnotationReviewDecision.CONFIRMED -> "Confirmed by reviewer"
                    AnnotationReviewDecision.DEFERRED -> "Deferred"
                    AnnotationReviewDecision.CORRECTED -> "Corrected by reviewer"
                  },
                  style = MaterialTheme.typography.caption,
                )
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                  verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                  TextButton(
                    onClick = { onPlaySpan(eventIndex, AnnotationPlaybackMode.AUDIO) },
                    enabled = canPlay(AnnotationPlaybackMode.AUDIO),
                    modifier =
                      Modifier.semantics(mergeDescendants = true) {
                        contentDescription = "Play source audio for event ${eventIndex + 1}"
                      },
                  ) {
                    Text("Play source")
                  }
                  TextButton(
                    onClick = { onPlaySpan(eventIndex, AnnotationPlaybackMode.GENERATED) },
                    enabled = canPlay(AnnotationPlaybackMode.GENERATED),
                    modifier =
                      Modifier.semantics(mergeDescendants = true) {
                        contentDescription = "Play reviewed notes for event ${eventIndex + 1}"
                      },
                  ) {
                    Text("Play reviewed")
                  }
                  TextButton(
                    onClick = { onPlaySpan(eventIndex, AnnotationPlaybackMode.AUDIO_GENERATED) },
                    enabled = canPlay(AnnotationPlaybackMode.AUDIO_GENERATED),
                    modifier =
                      Modifier.semantics(mergeDescendants = true) {
                        contentDescription = "Compare source audio and reviewed notes for event ${eventIndex + 1}"
                      },
                  ) {
                    Text("Compare")
                  }
                  TextButton(onClick = { onOpenEvent(eventIndex) }) { Text("Open event") }
                  TextButton(onClick = { onEditPitch(eventIndex) }, enabled = canEdit) { Text("Edit pitch/rest") }
                  TextButton(onClick = { onEditTiming(eventIndex) }, enabled = canEdit) { Text("Edit timing") }
                  if (event.reviewDecision == null) {
                    TextButton(onClick = { onReviewDecision(eventIndex, AnnotationReviewDecision.CONFIRMED) }, enabled = canEdit) {
                      Text("Confirm")
                    }
                    TextButton(onClick = { onReviewDecision(eventIndex, AnnotationReviewDecision.DEFERRED) }, enabled = canEdit) {
                      Text("Defer")
                    }
                  } else {
                    TextButton(onClick = { onReviewDecision(eventIndex, null) }, enabled = canEdit) { Text("Reopen") }
                  }
                }
              }
            }
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Spacer(Modifier.weight(1f))
          TextButton(onClick = onDismiss) { Text("Close") }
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
          onSelected = { register ->
            selectedRegister = register
          },
          optionToText = { register -> register?.name ?: "Rest" },
        )
        if (selectedNote != null) {
          HeroDropdown(
            label = "Note",
            options = noteOptions,
            selected = selectedNote,
            onSelected = { note ->
              preferredNote = note
            },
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

internal fun spectrogramFrameCenterTimeMs(
  spectrogram: SpectrogramData,
  frameIndex: Int,
  originMs: Double = 0.0,
): Double {
  val frameStartSamples = frameIndex * spectrogram.hopSizeSamples
  val centerOffsetSamples = spectrogram.fftSize / 2.0
  return originMs + (frameStartSamples + centerOffsetSamples) * 1000.0 / spectrogram.sampleRate
}

internal fun spectrogramFrameIndexAtTimeMs(
  spectrogram: SpectrogramData,
  timeMs: Double,
  originMs: Double = 0.0,
): Int? {
  if (spectrogram.frameCount == 0) return null
  val hopMs = spectrogram.hopSizeSamples * 1000.0 / spectrogram.sampleRate
  val centerOffsetMs = spectrogram.fftSize * 500.0 / spectrogram.sampleRate
  val frameIndex = ((timeMs - originMs - centerOffsetMs) / hopMs).roundToInt()
  return frameIndex.takeIf { index -> index in 0 until spectrogram.frameCount }
}

internal fun comparisonBandIndices(
  source: SpectrogramData,
  generated: SpectrogramData,
): IntArray {
  if (generated.frequencyBandCount == 0) return IntArray(source.frequencyBandCount) { -1 }
  val sourceMaximumFrequency = min(8_000.0, source.sampleRate / 2.0)
  val sourceMinimumFrequency = min(80.0, sourceMaximumFrequency)
  val generatedMaximumFrequency = min(8_000.0, generated.sampleRate / 2.0)
  val generatedMinimumFrequency = min(80.0, generatedMaximumFrequency)
  val sourceLogRange = ln(sourceMaximumFrequency / sourceMinimumFrequency)
  val generatedLogRange = ln(generatedMaximumFrequency / generatedMinimumFrequency)
  return IntArray(source.frequencyBandCount) { sourceBand ->
    val sourceBandFraction = (sourceBand + 0.5) / source.frequencyBandCount
    val frequencyHz =
      if (sourceLogRange > 0.0) {
        sourceMinimumFrequency * kotlin.math.exp(sourceLogRange * sourceBandFraction)
      } else {
        sourceMaximumFrequency
      }
    if (frequencyHz < generatedMinimumFrequency || frequencyHz > generatedMaximumFrequency) {
      -1
    } else if (generatedLogRange <= 0.0) {
      generated.frequencyBandCount / 2
    } else {
      (ln(frequencyHz / generatedMinimumFrequency) / generatedLogRange * generated.frequencyBandCount)
        .toInt()
        .coerceIn(0, generated.frequencyBandCount - 1)
    }
  }
}

private fun DrawScope.drawComparisonSpectrogramRows(
  audio: SpectrogramData,
  generated: SpectrogramData?,
  generatedBandIndices: IntArray?,
  rowStartMs: Long,
  rowEndMs: Long,
  generatedStartMs: Long,
) {
  if (rowEndMs <= rowStartMs || audio.frameCount == 0 || audio.frequencyBandCount == 0) return
  val audioHopMs = audio.hopSizeSamples * 1000.0 / audio.sampleRate
  val audioCenterOffsetMs = audio.fftSize * 500.0 / audio.sampleRate
  val halfHopMs = audioHopMs / 2.0
  val startFrame =
    (floor((rowStartMs - audioCenterOffsetMs - halfHopMs) / audioHopMs).toInt() + 1).coerceAtLeast(0)
  val endFrame =
    ceil((rowEndMs + halfHopMs - audioCenterOffsetMs) / audioHopMs).toInt().coerceAtMost(audio.frameCount)
  if (endFrame <= startFrame) return
  val pixelsPerMs = size.width / (rowEndMs - rowStartMs).toDouble()
  val cellWidth = (audioHopMs * pixelsPerMs).toFloat()
  val cellHeight = size.height / audio.frequencyBandCount
  val generatedSpectrogram =
    generated?.takeIf { spectrogram -> spectrogram.frameCount > 0 && spectrogram.frequencyBandCount > 0 }
  for (frame in startFrame until endFrame) {
    val frameTimeMs = frame * audioHopMs + audioCenterOffsetMs
    val x = ((frameTimeMs - rowStartMs - halfHopMs) * pixelsPerMs).toFloat()
    val generatedFrame =
      generatedSpectrogram?.let { spectrogram ->
        spectrogramFrameIndexAtTimeMs(spectrogram, frameTimeMs, generatedStartMs.toDouble())
      } ?: -1
    val audioOffset = frame * audio.frequencyBandCount
    val generatedOffset =
      if (generatedFrame >= 0) {
        generatedFrame * (generatedSpectrogram?.frequencyBandCount ?: 0)
      } else {
        0
      }
    for (band in 0 until audio.frequencyBandCount) {
      val audioLevel = (audio.magnitudes[audioOffset + band].toInt() and 0xff) / 255f
      val generatedBand = generatedBandIndices?.getOrNull(band) ?: -1
      val generatedLevel =
        if (generatedSpectrogram != null && generatedFrame >= 0 && generatedBand >= 0) {
          (generatedSpectrogram.magnitudes[generatedOffset + generatedBand].toInt() and 0xff) / 255f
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
