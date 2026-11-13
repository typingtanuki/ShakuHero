package com.shaku.hero.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Button
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntSize
import androidx.compose.ui.window.Dialog
import com.shaku.hero.data.NotationImageExportService
import com.shaku.hero.data.notation.NoteLayout
import kotlinx.coroutines.launch

@Composable
fun NotationImageExportDialog(
  title: String,
  uiState: SongPlaybackUiState,
  exportService: NotationImageExportService,
  onDismiss: () -> Unit,
) {
  val graphicsContext = LocalGraphicsContext.current
  val graphicsLayer = remember(graphicsContext) { graphicsContext.createGraphicsLayer() }
  DisposableEffect(graphicsContext, graphicsLayer) {
    onDispose { graphicsContext.releaseGraphicsLayer(graphicsLayer) }
  }
  val scope = rememberCoroutineScope()
  var isExporting by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }

  Dialog(onDismissRequest = { if (!isExporting) onDismiss() }) {
    Surface(
      modifier = Modifier.fillMaxSize(),
      shape = MaterialTheme.shapes.medium,
      color = MaterialTheme.colors.surface,
    ) {
      Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Export notation image", style = MaterialTheme.typography.h6)
        Text(title, style = MaterialTheme.typography.caption)
        Box(
          modifier =
            Modifier
              .weight(1f)
              .fillMaxWidth()
              .padding(vertical = 12.dp)
              .horizontalScroll(rememberScrollState())
              .verticalScroll(rememberScrollState()),
        ) {
          NotationImageSheet(
            uiState = uiState,
            modifier =
              Modifier.drawWithContent {
                graphicsLayer.record(this, layoutDirection, size.roundToIntSize()) {
                  this@drawWithContent.drawContent()
                }
                drawLayer(graphicsLayer)
              },
          )
        }
        errorMessage?.let { message ->
          Text(message, color = MaterialTheme.colors.error, style = MaterialTheme.typography.caption)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          TextButton(onClick = onDismiss, enabled = !isExporting) { Text("Cancel") }
          Button(
            onClick = {
              scope.launch {
                isExporting = true
                errorMessage = null
                try {
                  val bitmap = graphicsLayer.toImageBitmap()
                  require(bitmap.width > 0 && bitmap.height > 0) { "The notation image is empty." }
                  val pixels = IntArray(bitmap.width * bitmap.height)
                  bitmap.readPixels(pixels)
                  if (exportService.exportPng(title, bitmap.width, bitmap.height, pixels)) onDismiss()
                } catch (exception: Exception) {
                  errorMessage = exception.message ?: "Could not export the notation image."
                } finally {
                  isExporting = false
                }
              }
            },
            enabled = !isExporting && uiState.songNotes.isNotEmpty(),
          ) {
            if (isExporting) {
              CircularProgressIndicator(modifier = Modifier.height(18.dp).width(18.dp), strokeWidth = 2.dp)
            } else {
              Text("Export PNG")
            }
          }
        }
      }
    }
  }
}

@Composable
private fun NotationImageSheet(
  uiState: SongPlaybackUiState,
  modifier: Modifier = Modifier,
) {
  val exportState = remember(uiState) { StaticSongPlaybackUiState(uiState) }
  Row(modifier = modifier.width(1200.dp)) {
    Box(modifier = Modifier.fillMaxWidth()) {
      when (exportState.notation.layout) {
        NoteLayout.DYNAMIC ->
          Box(Modifier.height(dynamicExportHeight(exportState))) {
            DynamicNoteColumn(uiState = exportState, onNoteClick = {})
          }
        NoteLayout.WESTERN ->
          WesternNoteSheet(uiState = exportState, onNoteClick = {})
        NoteLayout.CARD ->
          NoteColumnsRightToLeft(uiState = exportState, onNoteClick = {})
      }
    }
  }
}

private fun dynamicExportHeight(uiState: SongPlaybackUiState): Dp {
  val kinkoTimingSong = uiState.selectedSong?.takeIf { it.kinkoScoreTiming != null }
  var elapsedDuration = 0
  var songDuration = 0
  uiState.songNotes.forEachIndexed { index, note ->
    val start = kinkoTimingSong?.noteStartInSixteenths(index)?.toInt() ?: elapsedDuration
    val duration = kinkoTimingSong?.noteDurationInSixteenths(index)?.toInt() ?: note.noteDuration
    songDuration = maxOf(songDuration, start + duration)
    elapsedDuration = start + duration
  }
  return (80 + (uiState.leadInUnits + songDuration) * 30).dp
}

private class StaticSongPlaybackUiState(
  private val source: SongPlaybackUiState,
) : SongPlaybackUiState by source {
  override val currentNoteIndex = -1
  override val loopStartIndex: Int? = null
  override val loopEndIndex: Int? = null
  override val playbackNoteIndex = -1
  override val playbackProgress = 0f
  override val isPlaybackInPause = false
  override val playAlongNoteIndex = -1
  override val playAlongProgress = 0f
  override val isPlayAlongInPause = false
  override val isPlaying = false
  override val isListening = false
}
