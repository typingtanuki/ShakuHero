package com.shaku.hero.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.AlertDialog
import androidx.compose.material.Button
import androidx.compose.material.Card
import androidx.compose.material.Checkbox
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.shaku.hero.ui.components.PageHeader
import com.shaku.hero.ui.toClipEntry
import com.shaku.hero.viewmodel.AnnotationReviewTrial
import com.shaku.hero.viewmodel.AnnotationViewModel
import com.shaku.hero.viewmodel.ReviewTrialCase
import com.shaku.hero.viewmodel.ReviewTrialMode
import com.shaku.hero.viewmodel.ReviewTrialPhase
import com.shaku.hero.viewmodel.ReviewTrialResult
import com.shaku.hero.viewmodel.ReviewTrialState
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun AnnotationReviewTrialScreen(
  onBack: () -> Unit,
  viewModel: AnnotationViewModel = koinViewModel(key = "annotation-review-trial"),
) {
  val trial by viewModel.reviewTrialState.collectAsState()
  val annotationState by viewModel.uiState.collectAsState()
  var reviewer by rememberSaveable { mutableStateOf("") }
  var reverseOrder by rememberSaveable { mutableStateOf(false) }
  var copiedResults by rememberSaveable { mutableStateOf(false) }
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()
  val lifecycleOwner = LocalLifecycleOwner.current
  val leaveTrial = {
    viewModel.finishReviewTrial()
    onBack()
  }
  val copyResults: (ReviewTrialState) -> Unit = { state ->
    scope.launch {
      clipboard.setClipEntry(AnnotationReviewTrial.csv(state).toClipEntry())
      copiedResults = true
    }
  }

  DisposableEffect(lifecycleOwner, viewModel) {
    val observer =
      LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_PAUSE) viewModel.pauseReviewTrial()
      }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val currentTrial = trial
  when {
    currentTrial == null -> {
      ReviewTrialPage(onBack = leaveTrial) {
        Text("Temporary paired annotation review", style = MaterialTheme.typography.h6)
        ReviewTrialLimitations()
        Text(
          "Six runs pair Basic and Assisted controls for three short synthetic clips. " +
            "Basic hides only Loop span and Split at playhead; Assisted includes them. " +
            "Both use this same app build, not a historical baseline APK.",
        )
        Text(
          "For each run, listen and correct the seeded notes, capture the correction, then undo your edits " +
            "and restore the original selection before finishing undo verification. Correction and undo scores " +
            "and exact reference times remain hidden until all six runs finish. " +
            "Correction boundaries allow ±50 ms; pitch/register and event count must match. Undo must restore the exact draft.",
        )
        Text(
          "Active time starts with your first editor touch after preparation. Pause or background the app " +
            "to stop timing, then resume explicitly. Actions count app touch gestures, including trial " +
            "controls, but exclude keyboard/IME keystrokes. This is not a count of semantic edits.",
        )
        Text(
          "Results stay only in this session's memory. Copy the CSV before leaving or process death; " +
            "the trial never saves a normal annotation draft.",
        )
        OutlinedTextField(
          value = reviewer,
          onValueChange = { reviewer = it },
          label = { Text("Reviewer name or identifier") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .toggleable(
                value = reverseOrder,
                role = Role.Checkbox,
                onValueChange = { reverseOrder = it },
              ).padding(vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(checked = reverseOrder, onCheckedChange = null)
          Text("Reverse paired control order")
        }
        Button(
          onClick = {
            copiedResults = false
            viewModel.startReviewTrial(reviewer.trim(), reverseOrder)
          },
          enabled = reviewer.isNotBlank(),
        ) { Text("Begin six-run trial") }
      }
    }

    currentTrial.phase == ReviewTrialPhase.EDITING || currentTrial.phase == ReviewTrialPhase.VERIFY_UNDO -> {
      val ready =
        !annotationState.isPreparing &&
          !annotationState.isSpectrogramPreparing &&
          annotationState.analysisStage == null &&
          annotationState.spectrogram != null &&
          annotationState.isAudioAvailable
      AnnotationScreen(
        onBack = leaveTrial,
        viewModel = viewModel,
        assistedControls = currentTrial.mode == ReviewTrialMode.ASSISTED,
        trialControls = {
          ReviewTrialRunControls(
            trial = currentTrial,
            ready = ready,
            onPause = viewModel::pauseReviewTrial,
            onCapture = viewModel::captureReviewTrialCorrection,
            onFinishUndo = viewModel::finishReviewTrialUndo,
            onCopy = { copyResults(currentTrial) },
          )
        },
      )
      if (currentTrial.paused) {
        AlertDialog(
          onDismissRequest = leaveTrial,
          title = { Text("Review trial paused") },
          text = {
            Text(
              "Timing is stopped and editing is blocked. Backgrounding the app also pauses the run. " +
                "Resume when ready; the app never resumes the trial automatically.",
            )
          },
          confirmButton = {
            TextButton(onClick = viewModel::resumeReviewTrial) { Text("Resume") }
          },
          dismissButton = {
            TextButton(onClick = leaveTrial) { Text("Leave trial") }
          },
        )
      }
    }

    else -> {
      ReviewTrialPage(onBack = leaveTrial) {
        val complete = currentTrial.phase == ReviewTrialPhase.COMPLETE
        Text(if (complete) "Trial complete" else "Run scored", style = MaterialTheme.typography.h6)
        ReviewTrialLimitations()
        Text("Reviewer: ${currentTrial.reviewer} · Protocol: ${AnnotationReviewTrial.PROTOCOL}")
        Text("Results are session-only. Copy the CSV before leaving; leaving discards this session.")
        Button(onClick = { copyResults(currentTrial) }, enabled = currentTrial.results.isNotEmpty()) {
          Text("Copy results CSV (${currentTrial.results.size})")
        }
        if (copiedResults) Text("Results CSV copied. Copy again after completing more runs.")
        if (!complete) {
          Button(
            onClick = {
              copiedResults = false
              viewModel.nextReviewTrialRun()
            },
          ) {
            Text(if (currentTrial.results.size == AnnotationReviewTrial.TOTAL_RUNS) "Finish session" else "Next run")
          }
        } else {
          TextButton(onClick = leaveTrial) { Text("Return to Tools") }
        }
        currentTrial.results.asReversed().forEach { result -> ReviewTrialResultCard(result, revealReference = complete) }
      }
    }
  }
}

@Composable
private fun ReviewTrialPage(
  onBack: () -> Unit,
  content: @Composable () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxSize().padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    PageHeader(title = "Review trial (temporary)", onBack = onBack, backDescription = "Leave trial and return to Tools")
    Column(
      modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
  }
}

@Composable
private fun ReviewTrialLimitations() {
  Text(
    "Synthetic usability trial only — not real-recording transcription accuracy. " +
      "Same-build control comparison, not a historical baseline. " +
      "No device performance or usability result exists until someone completes these runs on the target device.",
    style = MaterialTheme.typography.body2,
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewTrialRunControls(
  trial: ReviewTrialState,
  ready: Boolean,
  onPause: () -> Unit,
  onCapture: () -> Unit,
  onFinishUndo: () -> Unit,
  onCopy: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(
      "Temporary trial · Run ${trial.runIndex + 1}/${AnnotationReviewTrial.TOTAL_RUNS} · " +
        "${trial.case.title} · ${trial.mode.label()}",
      style = MaterialTheme.typography.subtitle2,
    )
    Text(
      if (trial.phase == ReviewTrialPhase.EDITING) {
        trial.case.instruction
      } else {
        "Correction captured; verdict remains hidden. Use Undo to restore the seeded events and " +
          "the selection from your first edit, then finish undo verification. Do not manually recreate the seed."
      },
      style = MaterialTheme.typography.body2,
    )
    Text("Synthetic usability, not real accuracy · Same build, not historical baseline", style = MaterialTheme.typography.caption)
    if (!ready) {
      Text("Preparing audio and spectrogram — trial timing and capture are unavailable.", style = MaterialTheme.typography.body2)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      TextButton(onClick = onPause, enabled = !trial.paused) { Text("Pause trial") }
      if (trial.phase == ReviewTrialPhase.EDITING) {
        Button(onClick = onCapture, enabled = ready && !trial.paused) { Text("Capture correction") }
      } else {
        Button(onClick = onFinishUndo, enabled = ready && !trial.paused) { Text("Finish undo verification") }
      }
      if (trial.results.isNotEmpty()) {
        TextButton(onClick = onCopy) { Text("Copy results CSV (${trial.results.size})") }
      }
    }
  }
}

@Composable
private fun ReviewTrialResultCard(
  result: ReviewTrialResult,
  revealReference: Boolean,
) {
  val case = ReviewTrialCase.entries.first { it.id == result.caseId }
  Card(modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text("Run ${result.order} · ${case.title} · ${result.mode.label()}", style = MaterialTheme.typography.subtitle1)
      Text("Active seconds: ${result.activeSeconds} · Touch gestures: ${result.actions}")
      if (revealReference) {
        Text(
          "Correction: ${if (result.correctionMatches) "PASS" else "FAIL"} · " +
            "Undo and selection: ${if (result.undoMatches) "PASS" else "FAIL"}",
        )
        Text(
          "Correction tolerance: ±50 ms · Maximum boundary error: " +
            (result.maxBoundaryErrorMs?.let { "$it ms" } ?: "unmatched events"),
        )
        Text("Exact synthetic reference (revealed after scoring)", style = MaterialTheme.typography.subtitle2)
        Text(
          case.referenceEvents.joinToString("\n") { event ->
            val pitch = event.note?.let { "${it.note.name} ${it.register.name}" } ?: "REST"
            "${event.startMs}–${event.endMs} ms: $pitch"
          },
          style = MaterialTheme.typography.body2,
        )
      } else {
        Text("Correction and undo scores remain hidden until all six runs finish.")
      }
    }
  }
}

private fun ReviewTrialMode.label(): String =
  when (this) {
    ReviewTrialMode.BASIC -> "Basic (Loop span / Split at playhead hidden)"
    ReviewTrialMode.ASSISTED -> "Assisted (Loop span / Split at playhead available)"
  }
