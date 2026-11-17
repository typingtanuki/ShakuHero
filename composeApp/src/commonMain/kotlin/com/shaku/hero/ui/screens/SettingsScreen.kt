package com.shaku.hero.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Divider
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Scaffold
import androidx.compose.material.Slider
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.notation.CardSize
import com.shaku.hero.data.notation.NotationFont
import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.notation.NoteLayout
import com.shaku.hero.data.notation.RegisterGlyphSet
import com.shaku.hero.data.notation.TimingNotation
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import com.shaku.hero.ui.components.DynamicNoteColumn
import com.shaku.hero.ui.components.HeroDropdown
import com.shaku.hero.ui.components.NoteColumnsRightToLeft
import com.shaku.hero.ui.components.PageHeader
import com.shaku.hero.ui.components.PitchMatchPrecisionSlider
import com.shaku.hero.ui.components.VolumeThresholdSlider
import com.shaku.hero.ui.components.WesternNoteSheet
import com.shaku.hero.viewmodel.HeroUiState
import com.shaku.hero.viewmodel.SettingsViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SettingsScreen(
  onBack: () -> Unit,
  viewModel: SettingsViewModel = koinViewModel(),
) {
  val customNotation by viewModel.customNotation.collectAsState()
  val pitchMatchPrecision by viewModel.pitchMatchPrecision.collectAsState()
  val volumeThreshold by viewModel.volumeThreshold.collectAsState()
  val settingsControls: @Composable (Modifier) -> Unit = { modifier ->
    Column(
      modifier = modifier,
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text("Custom preset", style = MaterialTheme.typography.h6)
      Text(
        text = "Note, register, card, and timing styles apply when Custom notation is selected.",
        style = MaterialTheme.typography.body2,
      )
      HeroDropdown(
        label = "Note Style",
        options = NoteGlyphSet.entries,
        selected = customNotation.noteGlyphSet,
        onSelected = viewModel::updateNoteGlyphSet,
        optionToText = { it.name.replace("_", " ") },
      )
      HeroDropdown(
        label = "Register Style",
        options = RegisterGlyphSet.entries,
        selected = customNotation.registerGlyphSet,
        onSelected = viewModel::updateRegisterGlyphSet,
        optionToText = { it.name.replace("_", " ") },
      )
      HeroDropdown(
        label = "Card Style",
        options = CardSize.entries,
        selected = customNotation.cardSize,
        onSelected = viewModel::updateCardSize,
        optionToText = { it.name.replace("_", " ") },
      )
      HeroDropdown(
        label = "Timing Style",
        options = TimingNotation.entries,
        selected = customNotation.timingNotation,
        onSelected = viewModel::updateTimingNotation,
        optionToText = { it.name.replace("_", " ") },
      )
      Text("Shared appearance", style = MaterialTheme.typography.h6)
      Text(
        text = "Font and size apply to the active notation and stay consistent when switching presets.",
        style = MaterialTheme.typography.body2,
      )
      HeroDropdown(
        label = "Font (all presets)",
        options = NotationFont.entries,
        selected = customNotation.notationFont,
        onSelected = viewModel::updateNotationFont,
        optionToText = { if (it == NotationFont.READABLE) "Modern" else "Classic" },
      )
      Text("Notation size (all presets): ${(customNotation.notationFontScale * 100).toInt()}%")
      Slider(
        value = customNotation.notationFontScale.coerceIn(0.75f, 1.5f),
        onValueChange = viewModel::updateNotationFontScale,
        valueRange = 0.75f..1.5f,
        steps = 2,
      )
      Spacer(modifier = Modifier.height(24.dp))
      Text("Audio Settings", style = MaterialTheme.typography.h6)
      PitchMatchPrecisionSlider(
        value = pitchMatchPrecision,
        onValueChange = viewModel::updatePitchMatchPrecision,
      )
      VolumeThresholdSlider(
        value = volumeThreshold,
        onValueChange = viewModel::updateVolumeThreshold,
      )
    }
  }
  val previewPanel: @Composable (Modifier) -> Unit = { modifier ->
    Box(
      modifier = modifier.background(MaterialTheme.colors.surface),
      contentAlignment = Alignment.Center,
    ) {
      PreviewNotation(uiState = HeroUiState(notation = customNotation, songNotes = PREVIEW_NOTES))
    }
  }
  Scaffold(
    topBar = {
      PageHeader(
        title = "Notation Settings",
        onBack = onBack,
        backDescription = "Back to main menu",
      )
    },
  ) { padding ->
    ResponsiveSettingsLayout(
      modifier = Modifier.fillMaxSize().padding(padding),
      settingsContent = settingsControls,
      previewContent = previewPanel,
    )
  }
}

@Composable
internal fun ResponsiveSettingsLayout(
  modifier: Modifier = Modifier,
  settingsContent: @Composable (Modifier) -> Unit,
  previewContent: @Composable (Modifier) -> Unit,
) {
  BoxWithConstraints(modifier = modifier) {
    if (maxWidth < 800.dp) {
      Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        settingsContent(Modifier.fillMaxWidth().padding(16.dp))
        Divider(modifier = Modifier.fillMaxWidth())
        previewContent(Modifier.fillMaxWidth().heightIn(min = 320.dp))
      }
    } else {
      Row(modifier = Modifier.fillMaxSize()) {
        settingsContent(
          Modifier
            .weight(1f)
            .fillMaxHeight()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        )
        Divider(modifier = Modifier.fillMaxHeight().width(1.dp))
        previewContent(Modifier.weight(1.5f).fillMaxHeight())
      }
    }
  }
}

private val PREVIEW_NOTES =
  listOf(
    ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 4),
    ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 2),
    ShakuhachiNoteWithRegister(ShakuhachiNote.REST, ShakuhachiRegister.OTSU, 2),
    ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.KAN, 1),
    ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.KAN, 1),
    ShakuhachiNoteWithRegister(ShakuhachiNote.REST, ShakuhachiRegister.KAN, 4),
    ShakuhachiNoteWithRegister(ShakuhachiNote.RI, ShakuhachiRegister.KAN, 8),
    ShakuhachiNoteWithRegister(ShakuhachiNote.HI, ShakuhachiRegister.KAN, 2),
  )

@Composable
fun PreviewNotation(uiState: HeroUiState) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Text(
      "Notation Preview",
      style = MaterialTheme.typography.h6,
      modifier = Modifier.padding(bottom = 16.dp),
    )

    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(300.dp)
          .padding(horizontal = 32.dp),
    ) {
      when (uiState.notation.layout) {
        NoteLayout.DYNAMIC ->
          DynamicNoteColumn(
            uiState = uiState,
            onNoteClick = null,
          )

        NoteLayout.WESTERN ->
          WesternNoteSheet(
            uiState = uiState,
            onNoteClick = null,
          )

        NoteLayout.CARD ->
          NoteColumnsRightToLeft(
            uiState = uiState,
            onNoteClick = null,
          )
      }
    }

    Spacer(modifier = Modifier.height(16.dp))
    Text(
      "The preview shows mixed notes and pauses using the actual game layout.",
      style = MaterialTheme.typography.caption,
    )
  }
}
