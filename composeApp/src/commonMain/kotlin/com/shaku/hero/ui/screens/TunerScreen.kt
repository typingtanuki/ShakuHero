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
import androidx.compose.material.AlertDialog
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Text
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
import com.shaku.hero.data.notation.supportsU
import com.shaku.hero.ui.components.HeroDropdown
import com.shaku.hero.ui.components.PageHeader
import com.shaku.hero.ui.components.permissionDialog
import com.shaku.hero.ui.components.tunerScaleCanvas
import com.shaku.hero.viewmodel.TunerViewModel
import org.koin.compose.viewmodel.koinViewModel

private val tunerNotationPresets =
  listOf(
    NotationPreset.Kinko,
    NotationPreset.Ksk,
    NotationPreset.Chikuho,
    NotationPreset.Tozan,
    NotationPreset.Myoan,
    NotationPreset.MyoanNumbers,
    NotationPreset.Western,
  )

private fun notationPresetLabel(preset: NotationPreset): String =
  when (preset) {
    NotationPreset.Kinko -> "Kinko"
    NotationPreset.Ksk -> "KSK"
    NotationPreset.Chikuho -> "Chikuho"
    NotationPreset.Tozan -> "Tozan"
    NotationPreset.Myoan -> "Myōan"
    NotationPreset.MyoanNumbers -> "Myōan numbers"
    NotationPreset.Western -> "Western"
    NotationPreset.Dynamic -> "Dynamic"
    is NotationPreset.Custom -> "Custom"
  }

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
    AlertDialog(
      onDismissRequest = {
        viewModel.cancelTozanPitchCapture()
        showTozanCalibration = false
      },
      title = { Text("Tozan pitch calibration") },
      text = {
        Column {
          Text("Play each selected modifier and register steadily to record its target and observed range.")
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
          if (entry != null) {
            Text("Saved: center ${entry.centerCents.toInt()}¢, range ${entry.minimumCents.toInt()}–${entry.maximumCents.toInt()}¢")
          }
          if (uiState.tozanPitchCaptureMessage.isNotEmpty()) {
            Text(uiState.tozanPitchCaptureMessage)
          }
        }
      },
      confirmButton = {
        Button(
          enabled = !uiState.tozanPitchCaptureActive || !uiState.isListening,
          onClick = { viewModel.captureTozanPitchTarget(tozanBaseNote, tozanModifier, tozanRegister) },
        ) {
          Text(if (uiState.tozanPitchCaptureActive && uiState.isListening) "Listening..." else "Capture target")
        }
      },
      dismissButton = {
        Row {
          if (entry != null) {
            Button(onClick = { viewModel.clearTozanPitchTarget(key) }) {
              Text("Clear")
            }
          }
          Button(
            onClick = {
              viewModel.cancelTozanPitchCapture()
              showTozanCalibration = false
            },
          ) {
            Text("Close")
          }
        }
      },
    )
  }

  if (showKskCalibration) {
    val key = KskPitchCalibrationKey(kskNote, kskRegister)
    val entry = uiState.kskPitchCalibration.entryFor(key)
    AlertDialog(
      onDismissRequest = {
        viewModel.cancelKskPitchCapture()
        showKskCalibration = false
      },
      title = { Text("KSK meri pitch calibration") },
      text = {
        Column {
          Text("Record your instrument's Tsu-meri or U target and accepted range. Kinko targets are unchanged.")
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
          if (entry != null) {
            Text("Saved: center ${entry.centerCents.toInt()}¢, range ${entry.minimumCents.toInt()}–${entry.maximumCents.toInt()}¢")
          }
          if (uiState.kskPitchCaptureMessage.isNotEmpty()) Text(uiState.kskPitchCaptureMessage)
        }
      },
      confirmButton = {
        Button(
          enabled = !uiState.kskPitchCaptureActive || !uiState.isListening,
          onClick = { viewModel.captureKskPitchTarget(kskNote, kskRegister) },
        ) {
          Text(if (uiState.kskPitchCaptureActive && uiState.isListening) "Listening..." else "Capture target")
        }
      },
      dismissButton = {
        Row {
          if (entry != null) Button(onClick = { viewModel.clearKskPitchTarget(key) }) { Text("Clear") }
          Button(
            onClick = {
              viewModel.cancelKskPitchCapture()
              showKskCalibration = false
            },
          ) { Text("Close") }
        }
      },
    )
  }

  // Clean up when screen is disposed (e.g., navigating away)
  DisposableEffect(Unit) {
    onDispose {
      viewModel.cleanup()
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
            HeroDropdown(
              label = "Length",
              options = ShakuhachiPitchDatabase.getAllLengths(),
              selected = uiState.selectedLength,
              onSelected = viewModel::setLength,
              optionToText = { "${it.value} shaku" },
            )

            if (uiState.customPitchRange != null) {
              Button(onClick = { viewModel.useCustomRange(!uiState.useCustomRange) }) {
                Text(if (uiState.useCustomRange) "Using custom tuning range" else "Use custom tuning range")
              }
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
              tunerNotationPresets.find { it.isSame(notationSettings) } ?: customNotationPreset
            HeroDropdown(
              label = "Notation",
              options = tunerNotationPresets + customNotationPreset,
              selected = selectedNotationPreset,
              onSelected = viewModel::setNotationPreset,
              optionToText = ::notationPresetLabel,
            )

            val instrumentPitchKey =
              InstrumentPitchCalibrationKey(uiState.selectedInstrumentPitchNote, uiState.selectedLength, uiState.selectedRegister)
            val selectedGlyphSet = uiState.notationSettings?.noteGlyphSet ?: NoteGlyphSet.KINKO_KANA
            HeroDropdown(
              label = "Measured pitch note",
              options =
                ShakuhachiNote.entries.filter { note ->
                  note != ShakuhachiNote.REST &&
                    note != ShakuhachiNote.PHRASE_END &&
                    (
                      note != ShakuhachiNote.KSK_U ||
                        (
                          selectedGlyphSet.supportsU() &&
                            uiState.selectedRegister == ShakuhachiRegister.OTSU
                        )
                    )
                },
              selected = uiState.selectedInstrumentPitchNote,
              onSelected = viewModel::setInstrumentPitchNote,
              optionToText = { ShakuhachiNoteNotationConverter.getLabel(it, selectedGlyphSet) },
            )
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

        // Start/stop recording button
        Button(
          onClick = {
            if (!uiState.isListening) {
              viewModel.startTuning()
            } else {
              viewModel.stopTuning()
            }
          },
          modifier = Modifier.fillMaxWidth().height(56.dp),
          colors =
            ButtonDefaults.buttonColors(
              backgroundColor =
                if (uiState.isListening) {
                  MaterialTheme.colors.error
                } else {
                  MaterialTheme.colors.primary
                },
              contentColor = MaterialTheme.colors.onPrimary,
            ),
        ) {
          Text(
            if (uiState.isListening) "STOP RECORDING" else "START RECORDING",
            style = MaterialTheme.typography.button,
          )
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
