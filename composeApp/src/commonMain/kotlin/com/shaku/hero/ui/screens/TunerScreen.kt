package com.shaku.hero.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.Button
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.LocalContentColor
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shaku.hero.data.InstrumentPitchCalibrationKey
import com.shaku.hero.data.KskPitchCalibrationKey
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.TozanPitchCalibrationKey
import com.shaku.hero.data.TozanPitchModifier
import com.shaku.hero.data.notation.NotationPreset
import com.shaku.hero.data.notation.NotationPresetId
import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.notation.RegisterGlyphSet
import com.shaku.hero.data.notation.ShakuhachiNoteNotationConverter
import com.shaku.hero.data.notation.ShakuhachiRegisterNotationConverter
import com.shaku.hero.ui.components.CustomPitchRangeToggle
import com.shaku.hero.ui.components.HeroDropdown
import com.shaku.hero.ui.components.HoverTooltip
import com.shaku.hero.ui.components.NotationPresetCatalog
import com.shaku.hero.ui.components.NotationPresetSelector
import com.shaku.hero.ui.components.PageHeader
import com.shaku.hero.ui.components.PitchCalibrationDialog
import com.shaku.hero.ui.components.PitchCalibrationRangeSummary
import com.shaku.hero.ui.components.ShakuhachiLengthSelector
import com.shaku.hero.ui.components.permissionDialog
import com.shaku.hero.ui.components.tunerScaleCanvas
import com.shaku.hero.viewmodel.TunerViewModel
import org.koin.compose.viewmodel.koinViewModel

/**
 * Tuner screen
 */
@Composable
fun tunerScreen(
  onBack: () -> Unit,
  onRequestMicrophonePermission: () -> Unit = {},
  viewModel: TunerViewModel = koinViewModel<TunerViewModel>(),
) {
  val uiState by viewModel.uiState.collectAsState()
  var showTozanCalibration by remember { mutableStateOf(false) }
  var showKskCalibration by remember { mutableStateOf(false) }
  var kskNote by remember { mutableStateOf(ShakuhachiNote.TSU_M) }
  var kskRegister by remember(uiState.selectedRegister) { mutableStateOf(uiState.selectedRegister) }
  var tozanBaseNote by remember { mutableStateOf(ShakuhachiNote.TSU) }
  var tozanModifier by remember { mutableStateOf(TozanPitchModifier.MERI) }
  var tozanRegister by remember(uiState.selectedRegister) { mutableStateOf(uiState.selectedRegister) }

  if (uiState.showPermissionDialog) {
    permissionDialog(
      onRequestPermission = {
        viewModel.clearPermissionDialog()
        onRequestMicrophonePermission()
      },
      onDismiss = viewModel::clearPermissionDialog,
    )
  }

  if (showTozanCalibration) {
    val key = TozanPitchCalibrationKey(tozanBaseNote, tozanModifier, tozanRegister)
    val entry = uiState.tozanPitchCalibration.entryFor(key)
    val clearTarget = entry?.let { { viewModel.clearTozanPitchTarget(key) } }
    PitchCalibrationDialog(
      title = "Tozan pitch calibration",
      description = "Play each selected modifier and register steadily to record its target and observed range.",
      savedTargetRange =
        entry?.let { calibration ->
          PitchCalibrationRangeSummary(
            centerCents = calibration.centerCents,
            minimumCents = calibration.minimumCents,
            maximumCents = calibration.maximumCents,
          )
        },
      message = uiState.tozanPitchCaptureMessage,
      isCaptureActive = uiState.tozanPitchCaptureActive,
      isListening = uiState.isListening,
      onCaptureTarget = { viewModel.captureTozanPitchTarget(tozanBaseNote, tozanModifier, tozanRegister) },
      onClearTarget = clearTarget,
      onClose = {
        viewModel.cancelTozanPitchCapture()
        showTozanCalibration = false
      },
    ) {
      HeroDropdown(
        label = "Base note",
        options =
          listOf(
            ShakuhachiNote.RO,
            ShakuhachiNote.TSU,
            ShakuhachiNote.RE,
            ShakuhachiNote.CHI,
            ShakuhachiNote.RI,
            ShakuhachiNote.HI,
          ),
        selected = tozanBaseNote,
        onSelected = { tozanBaseNote = it },
        optionToText = { ShakuhachiNoteNotationConverter.getLabel(it, NoteGlyphSet.TOZAN_KANA) },
      )
      HeroDropdown(
        label = "Modifier",
        options = TozanPitchModifier.entries,
        selected = tozanModifier,
        onSelected = { tozanModifier = it },
        optionToText = { it.name.replace('_', ' ') },
      )
      HeroDropdown(
        label = "Register",
        options = ShakuhachiPitchDatabase.getAllRegisters(),
        selected = tozanRegister,
        onSelected = { tozanRegister = it },
        optionToText = { ShakuhachiRegisterNotationConverter.getLabel(it, RegisterGlyphSet.ROMAJI) },
      )
    }
  }

  if (showKskCalibration) {
    val key = KskPitchCalibrationKey(kskNote, kskRegister)
    val entry = uiState.kskPitchCalibration.entryFor(key)
    val clearTarget = entry?.let { { viewModel.clearKskPitchTarget(key) } }
    PitchCalibrationDialog(
      title = "KSK meri pitch calibration",
      description = "Record your instrument's Tsu-meri or U target and accepted range. Kinko targets are unchanged.",
      savedTargetRange =
        entry?.let { calibration ->
          PitchCalibrationRangeSummary(
            centerCents = calibration.centerCents,
            minimumCents = calibration.minimumCents,
            maximumCents = calibration.maximumCents,
          )
        },
      message = uiState.kskPitchCaptureMessage,
      isCaptureActive = uiState.kskPitchCaptureActive,
      isListening = uiState.isListening,
      onCaptureTarget = { viewModel.captureKskPitchTarget(kskNote, kskRegister) },
      onClearTarget = clearTarget,
      onClose = {
        viewModel.cancelKskPitchCapture()
        showKskCalibration = false
      },
    ) {
      HeroDropdown(
        label = "KSK note",
        options = listOf(ShakuhachiNote.TSU_M, ShakuhachiNote.KSK_U),
        selected = kskNote,
        onSelected = {
          kskNote = it
          if (it == ShakuhachiNote.KSK_U) kskRegister = ShakuhachiRegister.OTSU
        },
        optionToText = { ShakuhachiNoteNotationConverter.getLabel(it, NoteGlyphSet.KSK_KANA) },
      )
      HeroDropdown(
        label = "Register",
        options =
          if (kskNote == ShakuhachiNote.KSK_U) {
            listOf(ShakuhachiRegister.OTSU)
          } else {
            ShakuhachiPitchDatabase.getAllRegisters()
          },
        selected = kskRegister,
        onSelected = { kskRegister = it },
        optionToText = { ShakuhachiRegisterNotationConverter.getLabel(it, RegisterGlyphSet.KANJI) },
      )
    }
  }

  // Clean up when screen is disposed (e.g., navigating away)
  DisposableEffect(Unit) {
    onDispose {
      viewModel.stopTuning()
    }
  }

  // New tuner layout with 2 columns
  Column(modifier = Modifier.fillMaxSize()) {
    PageHeader(
      title = "Tuner Mode",
      onBack = onBack,
      backDescription = "Back to Tools",
    )
    Row(
      modifier =
        Modifier
          .weight(1f)
          .fillMaxWidth()
          .padding(16.dp),
    ) {
      // Left column: User settings and Clarity Gauge
      Column(
        modifier =
          Modifier
            .weight(1f)
            .fillMaxHeight(),
      ) {
        Spacer(modifier = Modifier.height(24.dp))

        // Shakuhachi settings
        Surface(
          elevation = 2.dp,
          shape = MaterialTheme.shapes.medium,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Text(
              "Settings",
              style = MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.Bold),
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Length selector
            ShakuhachiLengthSelector(
              selectedLength = uiState.selectedLength,
              onLengthSelected = viewModel::setLength,
            )

            CustomPitchRangeToggle(
              isAvailable = uiState.customPitchRange != null,
              isEnabled = uiState.useCustomRange,
              onEnabledChange = viewModel::useCustomRange,
            )
            if (uiState.customPitchRange != null) {
              Text("Custom calibration covers Otsu and Kan; Dai-kan uses standard pitch targets.")
              Spacer(modifier = Modifier.height(8.dp))
            }

            // Register selector
            HeroDropdown(
              label = "Register",
              options = ShakuhachiPitchDatabase.getAllRegisters(),
              selected = uiState.selectedRegister,
              onSelected = viewModel::setRegister,
              optionToText = { ShakuhachiRegisterNotationConverter.getLabel(it, RegisterGlyphSet.ROMAJI) },
            )
            val notationSettings = uiState.notationSettings ?: NotationPreset.Kinko.toSettings()
            val customNotationPreset = NotationPreset.Custom(notationSettings)
            val selectedNotationPreset =
              NotationPresetCatalog.matchingBuiltIn(notationSettings) ?: customNotationPreset
            NotationPresetSelector(
              options = NotationPresetCatalog.builtInPresets + customNotationPreset,
              selectedPreset = selectedNotationPreset,
              onPresetSelected = { preset -> preset?.let(viewModel::setNotationPreset) },
            )

            val instrumentPitchKey =
              InstrumentPitchCalibrationKey(ShakuhachiNote.RO, uiState.selectedLength, uiState.selectedRegister)
            Button(
              onClick = viewModel::captureInstrumentPitchTarget,
              enabled = !uiState.instrumentPitchCaptureActive,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text("MEASURE THIS INSTRUMENT'S PITCH TARGET")
            }
            if (uiState.instrumentPitchCaptureMessage.isNotEmpty()) {
              Text(uiState.instrumentPitchCaptureMessage)
            }
            if (uiState.instrumentPitchCaptureActive) {
              Button(
                onClick = viewModel::cancelInstrumentPitchCapture,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text("CANCEL PITCH MEASUREMENT")
              }
            }
            if (uiState.instrumentPitchCalibration.entryFor(instrumentPitchKey) != null) {
              Button(
                onClick = { viewModel.clearInstrumentPitchTarget(instrumentPitchKey) },
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text("Clear personal pitch target")
              }
            }
          }
        }

        Button(onClick = { showTozanCalibration = true }, modifier = Modifier.fillMaxWidth()) {
          Text("CALIBRATE TOZAN MERI / KARI")
        }
        if (uiState.notationSettings?.presetId == NotationPresetId.KSK) {
          Button(onClick = { showKskCalibration = true }, modifier = Modifier.fillMaxWidth()) {
            Text("CALIBRATE KSK TSU-MERI / U")
          }
        }

        // Clarity Gauge (only shown when listening)
        if (uiState.isListening) {
          Spacer(modifier = Modifier.height(16.dp))
          Surface(
            elevation = 2.dp,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(16.dp)) {
              Text(
                "Sound Clarity",
                style = MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.Bold),
              )
              Spacer(modifier = Modifier.height(8.dp))
              LinearProgressIndicator(
                progress = uiState.clarity,
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color =
                  when {
                    uiState.clarity > 0.8f -> Color.Green
                    uiState.clarity > 0.5f -> Color(0xFFFFD700) // Gold
                    else -> Color.Red
                  },
                backgroundColor = MaterialTheme.colors.onSurface.copy(alpha = 0.1f),
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text =
                  when {
                    uiState.clarity > 0.8f -> "Clear"
                    uiState.clarity > 0.5f -> "Some Interference"
                    else -> "High Interference"
                  },
                style = MaterialTheme.typography.caption,
                modifier = Modifier.align(Alignment.End),
              )
            }
          }
        }

        if (uiState.calibrating) {
          Text(
            text = "Play ${listOf(
              "Otsu RO (lowest)",
              "Otsu HI (highest)",
              "Kan RO (lowest)",
              "Kan HI (highest)",
            ).getOrElse(uiState.calibrationStep) { "done" }} steadily for 2 seconds",
            style = MaterialTheme.typography.subtitle1,
          )
        } else {
          Button(onClick = viewModel::startCalibration, modifier = Modifier.fillMaxWidth()) {
            Text("CALIBRATE CUSTOM RANGE")
          }
        }

        Spacer(modifier = Modifier.weight(1f))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.Center,
        ) {
          HoverTooltip("Toggle tuner microphone") {
            IconButton(
              onClick = {
                if (uiState.isListening) {
                  viewModel.stopTuning()
                } else {
                  viewModel.startTuning()
                }
              },
            ) {
              Icon(
                if (uiState.isListening) Icons.Default.Mic else Icons.Default.MicOff,
                contentDescription = "Toggle microphone",
                tint = if (uiState.isListening) MaterialTheme.colors.primary else LocalContentColor.current,
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.width(16.dp))

      // Right column: The scale
      Column(
        modifier =
          Modifier
            .weight(2f)
            .fillMaxHeight(),
      ) {
        Text("Scale", style = MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.Bold))
        Spacer(modifier = Modifier.height(8.dp))

        // Scale canvas with note labels overlay
        androidx.compose.foundation.layout.Box(
          modifier =
            Modifier
              .weight(1f)
              .fillMaxWidth(),
        ) {
          tunerScaleCanvas(
            uiState = uiState,
            modifier = Modifier.fillMaxSize(),
          )
        }

        // Note information display at bottom of scale
        Surface(
          elevation = 2.dp,
          shape = MaterialTheme.shapes.medium,
          modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        ) {
          Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
          ) {
            NoteInfoItem("Lower", if (uiState.isListening) uiState.lowerNote?.name ?: "-" else "-")
            NoteInfoItem("Current", if (uiState.isListening) uiState.currentNote?.name ?: "-" else "-")
            NoteInfoItem("Upper", if (uiState.isListening) uiState.upperNote?.name ?: "-" else "-")
          }
        }
      }
    }
  }
}

@Composable
private fun NoteInfoItem(
  label: String,
  value: String,
) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(label, style = MaterialTheme.typography.caption)
    Text(
      value,
      style = MaterialTheme.typography.h6.copy(fontWeight = FontWeight.Bold),
      color = MaterialTheme.colors.primary,
    )
  }
}
