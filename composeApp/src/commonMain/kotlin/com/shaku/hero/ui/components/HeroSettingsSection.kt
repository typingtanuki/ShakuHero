package com.shaku.hero.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Switch
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shaku.hero.audio.SongToneStyle
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.TimeSignature
import com.shaku.hero.data.notation.NotationPreset
import com.shaku.hero.data.notation.NotationSettings
import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.notation.TimingNotation

/**
 * Hero mode settings section
 */
@Composable
fun HeroSettingsSection(
  uiState: HeroSettingsUiState,
  showNotationSelector: Boolean,
  isCompact: Boolean,
  onLengthChanged: (ShakuhachiLength) -> Unit,
  onBpmChanged: (Int) -> Unit,
  onNotationChanged: (NotationSettings?) -> Unit,
  onUseCustomRange: (Boolean) -> Unit = {},
  showTimeSignatureMarker: Boolean = true,
  showSongToneStyle: Boolean = false,
  onSongToneStyleChanged: (SongToneStyle) -> Unit = {},
  onShowSilentBeatMarkersChanged: (Boolean) -> Unit = {},
) {
  val selectedLength = uiState.selectedLength
  val bpm = uiState.bpm
  val notation = uiState.notation
  val selectedSong = uiState.selectedSong

  Surface(
    elevation = if (isCompact) 1.dp else 2.dp,
    shape = MaterialTheme.shapes.medium,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(if (isCompact) 8.dp else 12.dp)) {
      if (!isCompact) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            "Settings",
            style = MaterialTheme.typography.subtitle2.copy(fontWeight = FontWeight.Bold),
          )
          if (selectedSong != null) {
            Spacer(modifier = Modifier.weight(1f))
            Text(
              selectedSong.title,
              style = MaterialTheme.typography.body2.copy(fontWeight = FontWeight.Medium),
              color = MaterialTheme.colors.primary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
      }

      if (uiState.customPitchRange != null) {
        TextButton(onClick = { onUseCustomRange(!uiState.useCustomRange) }) {
          Text(if (uiState.useCustomRange) "Using custom tuning range" else "Use custom tuning range")
        }
      }

      if (isCompact) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth(),
        ) {
          // Length
          HeroDropdown(
            label = "Length",
            options = ShakuhachiPitchDatabase.getAllLengths(),
            selected = selectedLength,
            onSelected = onLengthChanged,
            optionToText = { "${it.value} shaku" },
            modifier = Modifier.weight(1f),
          )

          Spacer(modifier = Modifier.width(8.dp))

          // BPM
          HeroDropdown(
            label = "BPM",
            options = listOf(20, 30, 40, 50, 60, 72, 80, 90, 100, 120),
            selected = bpm,
            onSelected = onBpmChanged,
            optionToText = { "$it BPM" },
            modifier = Modifier.weight(1f),
          )

          if (showNotationSelector) {
            Spacer(modifier = Modifier.width(8.dp))
            NotationStyleDropdown(
              notation = notation,
              onNotationChanged = onNotationChanged,
              modifier = Modifier.weight(1.2f),
            )
          }
        }

        if (selectedSong != null) {
          Spacer(modifier = Modifier.height(4.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
          ) {
            if (showTimeSignatureMarker) {
              TimeSignatureMarker(timeSignature = selectedSong.timeSignature)
              Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
              selectedSong.title,
              style = MaterialTheme.typography.caption.copy(fontWeight = FontWeight.Medium),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              color = MaterialTheme.colors.primary,
            )
          }
        }
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            HeroDropdown(
              label = "Length",
              options = ShakuhachiPitchDatabase.getAllLengths(),
              selected = selectedLength,
              onSelected = onLengthChanged,
              optionToText = { "${it.value} shaku" },
              modifier = Modifier.weight(1f),
            )
            HeroDropdown(
              label = "Tempo",
              options = listOf(20, 30, 40, 50, 60, 72, 80, 90, 100, 120),
              selected = bpm,
              onSelected = onBpmChanged,
              optionToText = { "$it BPM" },
              modifier = Modifier.weight(1f),
            )
          }

          if (showNotationSelector) {
            NotationStyleDropdown(
              notation = notation,
              onNotationChanged = onNotationChanged,
              modifier = Modifier.fillMaxWidth(),
            )
          }

          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Show silent beat markers", modifier = Modifier.weight(1f))
            Switch(checked = uiState.showSilentBeatMarkers, onCheckedChange = onShowSilentBeatMarkersChanged)
          }

          if (showSongToneStyle) {
            HeroDropdown(
              label = "Tone generator",
              options = SongToneStyle.entries,
              selected = uiState.songToneStyle,
              onSelected = onSongToneStyleChanged,
              optionToText = { if (it == SongToneStyle.NEUTRAL) "Neutral" else "Interpretive (experimental)" },
            )
            if (uiState.songToneStyle == SongToneStyle.INTERPRETIVE) {
              Text(
                "Adds restrained pitch flourishes; not a school-specific interpretation.",
                style = MaterialTheme.typography.caption,
              )
            }
          }

          if (selectedSong != null && showTimeSignatureMarker) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              TimeSignatureMarker(timeSignature = selectedSong.timeSignature)
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                selectedSong.title,
                style = MaterialTheme.typography.body2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }
  }
}

/**
 * Displays the current time signature as a formatted string (e.g., "4/4", "6/8").
 *
 * @param timeSignature The time signature to display.
 * @param modifier Modifier for styling and layout.
 */
@Composable
private fun TimeSignatureMarker(
  timeSignature: TimeSignature,
  modifier: Modifier = Modifier,
) {
  Text(
    text = timeSignature.format(),
    style = MaterialTheme.typography.body2.copy(fontWeight = FontWeight.Bold),
    color = MaterialTheme.colors.primary,
    modifier = modifier,
  )
}

@Composable
private fun NotationStyleDropdown(
  notation: NotationSettings,
  onNotationChanged: (NotationSettings?) -> Unit,
  modifier: Modifier = Modifier,
) {
  val presets =
    listOf(
      NotationPreset.Kinko,
      NotationPreset.Ksk,
      NotationPreset.Chikuho,
      NotationPreset.Tozan,
      NotationPreset.Myoan,
      NotationPreset.MyoanNumbers,
      NotationPreset.Western,
    )

  val selectedPreset = presets.find { it.isSame(notation) }

  Column(modifier = modifier) {
    HeroDropdown(
      label = "Notation",
      options = presets + listOf(null), // null for custom
      selected = selectedPreset,
      onSelected = { preset ->
        onNotationChanged(preset?.toSettings())
      },
      optionToText = { preset ->
        when (preset) {
          NotationPreset.Kinko -> "Kinko"
          NotationPreset.Ksk -> "KSK"
          NotationPreset.Chikuho -> "Chikuho"
          NotationPreset.Tozan -> "Tozan"
          NotationPreset.Myoan -> "Myōan"
          NotationPreset.MyoanNumbers -> "Myōan numbers"
          NotationPreset.Western -> "Western"
          null -> "Custom"
          else -> "Unknown"
        }
      },
    )

    if (notation.noteGlyphSet == NoteGlyphSet.KSK_KANA) {
      HeroDropdown(
        label = "Timing",
        options = listOf(TimingNotation.KINKO_DOTS, TimingNotation.TOZAN_TICKS),
        selected = notation.timingNotation,
        onSelected = { onNotationChanged(notation.copy(timingNotation = it)) },
        optionToText = {
          if (it == TimingNotation.KINKO_DOTS) "Kinko dots" else "Tozan vertical ticks"
        },
      )
    }
  }
}
