package com.shaku.hero.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.material.AlertDialog
import androidx.compose.material.Button
import androidx.compose.material.Text
import androidx.compose.runtime.Composable

data class PitchCalibrationRangeSummary(
  val centerCents: Float,
  val minimumCents: Float,
  val maximumCents: Float,
)

@Composable
fun PitchCalibrationDialog(
  title: String,
  description: String,
  savedTargetRange: PitchCalibrationRangeSummary?,
  message: String,
  isCaptureActive: Boolean,
  isListening: Boolean,
  onCaptureTarget: () -> Unit,
  onClearTarget: (() -> Unit)?,
  onClose: () -> Unit,
  selectors: @Composable ColumnScope.() -> Unit,
) {
  AlertDialog(
    onDismissRequest = onClose,
    title = { Text(title) },
    text = {
      Column {
        Text(description)
        selectors()
        savedTargetRange?.let { range ->
          Text(
            "Saved: center ${range.centerCents.toInt()}¢, range ${range.minimumCents.toInt()}–${range.maximumCents.toInt()}¢",
          )
        }
        if (message.isNotEmpty()) Text(message)
      }
    },
    confirmButton = {
      Button(
        enabled = !isCaptureActive || !isListening,
        onClick = onCaptureTarget,
      ) {
        Text(if (isCaptureActive && isListening) "Listening..." else "Capture target")
      }
    },
    dismissButton = {
      Row {
        onClearTarget?.let { clearTarget ->
          Button(onClick = clearTarget) {
            Text("Clear")
          }
        }
        Button(onClick = onClose) {
          Text("Close")
        }
      }
    },
  )
}
