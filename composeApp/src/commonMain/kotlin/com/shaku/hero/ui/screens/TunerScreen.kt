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
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.notation.RegisterGlyphSet
import com.shaku.hero.data.notation.ShakuhachiRegisterNotationConverter
import com.shaku.hero.ui.components.HeroDropdown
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

  if (uiState.showPermissionDialog) {
    permissionDialog(
      onRequestPermission = {
        viewModel.clearPermissionDialog()
        onRequestMicrophonePermission()
      },
      onDismiss = viewModel::clearPermissionDialog,
    )
  }

  // Clean up when screen is disposed (e.g., navigating away)
  DisposableEffect(Unit) {
    onDispose {
      viewModel.cleanup()
    }
  }

  // New tuner layout with 2 columns
  Row(
    modifier =
      Modifier
        .fillMaxSize()
        .padding(16.dp),
  ) {
    // Left column: User settings and Clarity Gauge
    Column(
      modifier =
        Modifier
          .weight(1f)
          .fillMaxHeight(),
    ) {
      // Header with back button
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        IconButton(onClick = onBack) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          "Tuner Mode",
          style = MaterialTheme.typography.h5.copy(fontWeight = FontWeight.Bold),
          modifier = Modifier.weight(1f),
        )
      }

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
