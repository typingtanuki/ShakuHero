package com.shaku.hero.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.notation.RegisterGlyphSet
import com.shaku.hero.data.notation.ShakuhachiNoteNotationConverter
import com.shaku.hero.data.notation.ShakuhachiRegisterNotationConverter
import com.shaku.hero.data.notation.supportsU
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.round

@Composable
fun NoteInfoTooltip(
  note: ShakuhachiNoteWithRegister,
  length: ShakuhachiLength,
  modifier: Modifier = Modifier,
  glyphSet: NoteGlyphSet = NoteGlyphSet.KINKO_KANA,
) {
  val frequency =
    remember(note, length, glyphSet) {
      ShakuhachiPitchDatabase
        .getPitches(length, note.register, includeKskSpecificNotes = glyphSet.supportsU())
        .find { it.note == note.note }
        ?.frequency
    }

  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Surface(
      modifier =
        modifier
          .shadow(4.dp, RoundedCornerShape(4.dp))
          .border(1.dp, MaterialTheme.colors.onSurface.copy(alpha = 0.12f), RoundedCornerShape(4.dp)),
      color = MaterialTheme.colors.surface,
      shape = RoundedCornerShape(4.dp),
    ) {
      Column(modifier = Modifier.padding(8.dp)) {
        if (note.note == ShakuhachiNote.REST) {
          TooltipItem("Type", "Pause")
          TooltipItem("Duration", note.noteDuration.toString())
        } else {
          TooltipItem(
            "Note",
            ShakuhachiNoteNotationConverter.getLabel(note.note, glyphSet).let { label ->
              val romaji = ShakuhachiNoteNotationConverter.getLabel(note.note, NoteGlyphSet.KINKO_ROMAJI)
              if (romaji.isEmpty()) label else "$label ($romaji)"
            },
          )
          TooltipItem(
            "Register",
            "${ShakuhachiRegisterNotationConverter.getLabel(note.register, RegisterGlyphSet.KANJI)} " +
              "(${ShakuhachiRegisterNotationConverter.getLabel(note.register, RegisterGlyphSet.ROMAJI)})",
          )
          frequency?.let {
            TooltipItem("Frequency", "${formatFloat(it)} Hz")
          }
          TooltipItem("Duration", note.noteDuration.toString())
          TooltipItem("Tremolo", formatFloat(note.tremoloAmplitude))
          TooltipItem("Volume", formatFloat(note.attackStrength))
          TooltipItem("Vibrato", formatFloat(note.vibrato))
          TooltipItem("Attack", formatFloat(note.attackStrength))
          TooltipItem("Release", formatFloat(note.releaseStrength))
          TooltipItem("Decay", formatFloat(note.decay))
          TooltipItem("Pitch Bend", formatFloat(note.pitchBend))
          TooltipItem("Expression", formatFloat(note.expression))
          TooltipItem("Brightness", formatFloat(note.brightness))
          TooltipItem("Aftertouch", formatFloat(note.aftertouch))
          TooltipItem("Portamento", note.portamento.toString())
        }
      }
    }
  }
}

private fun formatFloat(value: Float): String = (round(value * 100) / 100.0).toString()

@Composable
private fun TooltipItem(
  label: String,
  value: String,
) {
  Row(
    modifier = Modifier.padding(vertical = 1.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = "$label:",
      fontSize = 11.sp,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f),
    )
    Spacer(modifier = Modifier.width(4.dp))
    Text(
      text = value,
      fontSize = 11.sp,
      color = MaterialTheme.colors.onSurface,
    )
  }
}
