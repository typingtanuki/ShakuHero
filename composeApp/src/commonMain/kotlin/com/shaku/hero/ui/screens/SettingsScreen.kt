package com.shaku.hero.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Divider
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.ExposedDropdownMenuBox
import androidx.compose.material.ExposedDropdownMenuDefaults
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Scaffold
import androidx.compose.material.Text
import androidx.compose.material.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.notation.CardSize
import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.notation.NoteLayout
import com.shaku.hero.data.notation.RegisterGlyphSet
import com.shaku.hero.data.notation.ShakuhachiNotation
import com.shaku.hero.data.notation.TimingNotation
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import com.shaku.hero.ui.components.CardType
import com.shaku.hero.ui.components.NoteColumnCard
import com.shaku.hero.viewmodel.SettingsViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SettingsScreen(
  onBack: () -> Unit,
  viewModel: SettingsViewModel = koinViewModel(),
) {
  val customNotation by viewModel.customNotation.collectAsState()

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Notation Settings") },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
      )
    },
  ) { padding ->
    Row(
      modifier =
        Modifier
          .fillMaxSize()
          .padding(padding),
    ) {
      // Left side: Settings Selectors
      Column(
        modifier =
          Modifier
            .weight(1f)
            .fillMaxHeight()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        SettingsDropdown(
          label = "Note Style",
          options = NoteGlyphSet.entries,
          selected = customNotation.noteGlyphSet,
          onSelected = viewModel::updateNoteGlyphSet,
        )

        SettingsDropdown(
          label = "Register Style",
          options = RegisterGlyphSet.entries,
          selected = customNotation.registerGlyphSet,
          onSelected = viewModel::updateRegisterGlyphSet,
        )

        SettingsDropdown(
          label = "Card Style",
          options = CardSize.entries,
          selected = customNotation.cardSize,
          onSelected = viewModel::updateCardSize,
        )

        SettingsDropdown(
          label = "Timing Style",
          options = TimingNotation.entries,
          selected = customNotation.timingNotation,
          onSelected = viewModel::updateTimingNotation,
        )

        SettingsDropdown(
          label = "Layout",
          options = NoteLayout.entries,
          selected = customNotation.layout,
          onSelected = viewModel::updateNoteLayout,
        )
      }

      Divider(
        modifier =
          Modifier
            .fillMaxHeight()
            .width(1.dp),
      )

      // Right side: Preview
      Box(
        modifier =
          Modifier
            .weight(1.5f)
            .fillMaxHeight()
            .background(MaterialTheme.colors.surface),
        contentAlignment = Alignment.Center,
      ) {
        PreviewNotation(customNotation = ShakuhachiNotation(customNotation))
      }
    }
  }
}

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun <T : Enum<T>> SettingsDropdown(
  label: String,
  options: List<T>,
  selected: T,
  onSelected: (T) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }

  ExposedDropdownMenuBox(
    expanded = expanded,
    onExpandedChange = { expanded = !expanded },
  ) {
    OutlinedTextField(
      value = selected.name.replace("_", " "),
      onValueChange = {},
      readOnly = true,
      label = { Text(label) },
      trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
      modifier = Modifier.fillMaxWidth(),
    )
    ExposedDropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
    ) {
      options.forEach { option ->
        DropdownMenuItem(
          onClick = {
            onSelected(option)
            expanded = false
          },
        ) {
          Text(text = option.name.replace("_", " "))
        }
      }
    }
  }
}

@Composable
fun PreviewNotation(customNotation: ShakuhachiNotation) {
  val notes =
    listOf(
      ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 4, 0),
      ShakuhachiNoteWithRegister(ShakuhachiNote.TSU, ShakuhachiRegister.OTSU, 2, 2),
      ShakuhachiNoteWithRegister(ShakuhachiNote.RE, ShakuhachiRegister.KAN, 1, 0),
      ShakuhachiNoteWithRegister(ShakuhachiNote.CHI, ShakuhachiRegister.KAN, 1, 4),
    )

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Text(
      "Notation Preview",
      style = MaterialTheme.typography.h6,
      modifier = Modifier.padding(bottom = 16.dp),
    )

    Row(
      modifier = Modifier.height(120.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      var prevTotal = 0
      notes.forEachIndexed { index, note ->
        // Note Card
        val markup =
          customNotation.getNoteDurationMarkup(note.noteDuration, prevTotal, note.tremolo > 0)
        NoteColumnCard(
          type = CardType.NOTE,
          note = note,
          duration = note.noteDuration,
          showRegister = true,
          isCurrent = index == 1,
          isPlayed = index == 0,
          markup = markup,
          notation = customNotation,
        )

        // If Kinko Dots, and duration <= 2, we might need duration cards, but let's keep it simple for preview
        // Or if there is a pause
        if (note.pauseDuration > 0) {
          val pauseMarkup =
            customNotation.getPauseDurationMarkup(note.pauseDuration, prevTotal + note.noteDuration)
          NoteColumnCard(
            type = CardType.PAUSE,
            note = null,
            duration = note.pauseDuration,
            showRegister = false,
            isCurrent = false,
            isPlayed = false,
            markup = pauseMarkup,
            notation = customNotation,
          )
        }

        prevTotal += note.noteDuration + note.pauseDuration
      }
    }

    Spacer(modifier = Modifier.height(16.dp))
    Text(
      "The preview shows mixed notes and pauses.",
      style = MaterialTheme.typography.caption,
    )
  }
}
