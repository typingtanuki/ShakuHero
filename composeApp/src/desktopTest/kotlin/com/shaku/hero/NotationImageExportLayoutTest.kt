package com.shaku.hero

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.MaterialTheme
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.notation.CardSize
import com.shaku.hero.data.notation.NotationSettings
import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.notation.NoteLayout
import com.shaku.hero.data.notation.RegisterGlyphSet
import com.shaku.hero.data.notation.TimingNotation
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import com.shaku.hero.ui.components.NotationImageSheet
import com.shaku.hero.ui.components.SongPlaybackUiState
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NotationImageExportLayoutTest {
  @Test
  fun allNotationLayoutsRenderInTheScrollableExportPreview() {
    NoteLayout.entries.forEach { layout ->
      var notationSheetSize: IntSize? = null
      val scene =
        ImageComposeScene(
          width = 1200,
          height = 800,
          density = Density(1f),
          coroutineContext = Dispatchers.Unconfined,
          content = {
            MaterialTheme {
              Box(
                modifier =
                  Modifier
                    .fillMaxSize()
                    .horizontalScroll(rememberScrollState())
                    .verticalScroll(rememberScrollState()),
              ) {
                NotationImageSheet(
                  uiState = ExportLayoutUiState(layout),
                  modifier = Modifier.onSizeChanged { notationSheetSize = it },
                )
              }
            }
          },
        )

      try {
        val image = scene.render()
        try {
          assertEquals(1200, image.width)
          assertEquals(800, image.height)
          val measuredHeight = notationSheetSize?.height ?: 0
          assertTrue(measuredHeight > 800, "Expected full notation height for $layout, measured $measuredHeight")
        } finally {
          image.close()
        }
      } finally {
        scene.close()
      }
    }
  }
}

private class ExportLayoutUiState(
  override val notation: NotationSettings,
) : SongPlaybackUiState {
  constructor(layout: NoteLayout) : this(
    NotationSettings(
      noteGlyphSet = NoteGlyphSet.KINKO_KANA,
      registerGlyphSet = RegisterGlyphSet.KANJI,
      cardSize = CardSize.FIXED,
      timingNotation = TimingNotation.KINKO_DOTS,
      layout = layout,
    ),
  )

  override val selectedSong: ShakuhachiSong? = null
  override val errorTitle: String? = null
  override val errorMessage: String? = null
  override val songNotes =
    List(60) { ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, noteDuration = 16) }
  override val currentNoteIndex = -1
  override val playbackNoteIndex = -1
  override val playbackProgress = 0f
  override val isPlaybackInPause = false
  override val playAlongNoteIndex = -1
  override val playAlongProgress = 0f
  override val isPlayAlongInPause = false
  override val isPlaying = false
  override val loopStartIndex: Int? = null
  override val loopEndIndex: Int? = null
  override val isListening = false
  override val isMicrophoneEnabled = false
  override val isDynamic = notation.layout == NoteLayout.DYNAMIC
  override val lastDetectedPitch: Pair<String, Float>? = null
  override val pitchProximity = 0f
  override val noteCorrectDurationProgress = emptyMap<Int, Float>()
  override val selectedLength = ShakuhachiLength.L_1_8
  override val totalNotes = 1
  override val countdownSeconds = 0
  override val leadInUnits = 0
  override val showSilentBeatMarkers = false
}
