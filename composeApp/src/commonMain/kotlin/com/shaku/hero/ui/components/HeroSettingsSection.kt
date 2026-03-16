package com.shaku.hero.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shaku.hero.data.CardStyle
import com.shaku.hero.data.NotationStyle
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiSong

/**
 * Hero mode settings section
 */
@Composable
fun heroSettingsSection(
  selectedLength: ShakuhachiLength,
  bpm: Int,
  notationStyle: NotationStyle,
  cardStyle: CardStyle,
  showNotationSelector: Boolean,
  isCompact: Boolean,
  selectedSong: ShakuhachiSong? = null,
  onLengthChanged: (ShakuhachiLength) -> Unit,
  onBpmChanged: (Int) -> Unit,
  onNotationStyleChanged: (NotationStyle) -> Unit,
  onCardStyleChanged: (CardStyle) -> Unit,
) {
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
          Text("Settings", style = MaterialTheme.typography.subtitle2.copy(fontWeight = FontWeight.Bold))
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

      if (isCompact) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          // Length
          shakuhachiDropdownSelector(
            selectedLength = selectedLength,
            onLengthChanged = onLengthChanged,
            showRegister = false,
          )

          Spacer(modifier = Modifier.width(8.dp))

          // BPM
          bpmSelector(bpm, onBpmChanged)

          if (showNotationSelector) {
            Spacer(modifier = Modifier.width(8.dp))
            notationSelector(notationStyle, onNotationStyleChanged)
            Spacer(modifier = Modifier.width(8.dp))
            cardStyleSelector(cardStyle, onCardStyleChanged)
          }

          if (selectedSong != null) {
            Spacer(modifier = Modifier.weight(1f))
            Text(
              selectedSong.title,
              style = MaterialTheme.typography.caption.copy(fontWeight = FontWeight.Medium),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(start = 8.dp),
            )
          }
        }
      } else {
        // Expanded layout
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("Length:", modifier = Modifier.width(80.dp), fontSize = 14.sp)
          Spacer(modifier = Modifier.width(8.dp))
          shakuhachiDropdownSelector(
            selectedLength = selectedLength,
            onLengthChanged = onLengthChanged,
            showRegister = false,
          )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("Tempo:", modifier = Modifier.width(80.dp), fontSize = 14.sp)
          Spacer(modifier = Modifier.width(8.dp))
          bpmSelector(bpm, onBpmChanged)
        }

        if (showNotationSelector) {
          Spacer(modifier = Modifier.height(8.dp))
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Notation:", modifier = Modifier.width(80.dp), fontSize = 14.sp)
            Spacer(modifier = Modifier.width(8.dp))
            notationSelector(notationStyle, onNotationStyleChanged)
          }
          Spacer(modifier = Modifier.height(8.dp))
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Style:", modifier = Modifier.width(80.dp), fontSize = 14.sp)
            Spacer(modifier = Modifier.width(8.dp))
            cardStyleSelector(cardStyle, onCardStyleChanged)
          }
        }
      }
    }
  }
}

@Composable
private fun bpmSelector(
  bpm: Int,
  onBpmChanged: (Int) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  val bpmOptions = listOf(40, 50, 60, 72, 80, 90, 100, 120)

  androidx.compose.foundation.layout.Box {
    Button(
      onClick = { expanded = true },
      colors =
        ButtonDefaults.buttonColors(
          backgroundColor = MaterialTheme.colors.surface,
          contentColor = MaterialTheme.colors.onSurface,
        ),
      border = ButtonDefaults.outlinedBorder,
      modifier = Modifier.height(36.dp),
    ) {
      Text("$bpm BPM", fontSize = 13.sp)
      Icon(Icons.Default.ArrowDropDown, contentDescription = null)
    }

    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
    ) {
      bpmOptions.forEach { option ->
        DropdownMenuItem(onClick = {
          onBpmChanged(option)
          expanded = false
        }) {
          Text("$option BPM")
        }
      }
    }
  }
}

@Composable
private fun notationSelector(
  notationStyle: NotationStyle,
  onNotationStyleChanged: (NotationStyle) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }

  androidx.compose.foundation.layout.Box {
    Button(
      onClick = { expanded = true },
      colors =
        ButtonDefaults.buttonColors(
          backgroundColor = MaterialTheme.colors.surface,
          contentColor = MaterialTheme.colors.onSurface,
        ),
      border = ButtonDefaults.outlinedBorder,
      modifier = Modifier.height(36.dp),
    ) {
      Text(
        when (notationStyle) {
          NotationStyle.KINKO -> "Kinko"
          NotationStyle.CHIKUHO -> "Chikuho"
          NotationStyle.WESTERN -> "Western"
          NotationStyle.DYNAMIC -> "Dynamic"
        },
        fontSize = 13.sp,
      )
      Icon(Icons.Default.ArrowDropDown, contentDescription = null)
    }

    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
    ) {
      NotationStyle.entries.forEach { style ->
        DropdownMenuItem(onClick = {
          onNotationStyleChanged(style)
          expanded = false
        }) {
          Text(
            when (style) {
              NotationStyle.KINKO -> "Kinko"
              NotationStyle.CHIKUHO -> "Chikuho"
              NotationStyle.WESTERN -> "Western"
              NotationStyle.DYNAMIC -> "Dynamic"
            },
          )
        }
      }
    }
  }
}

@Composable
private fun cardStyleSelector(
  cardStyle: CardStyle,
  onCardStyleChanged: (CardStyle) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }

  androidx.compose.foundation.layout.Box {
    Button(
      onClick = { expanded = true },
      colors =
        ButtonDefaults.buttonColors(
          backgroundColor = MaterialTheme.colors.surface,
          contentColor = MaterialTheme.colors.onSurface,
        ),
      border = ButtonDefaults.outlinedBorder,
      modifier = Modifier.height(36.dp),
    ) {
      Text(
        when (cardStyle) {
          CardStyle.KANA -> "Kana"
          CardStyle.ENGLISH -> "English"
          CardStyle.NUMBER -> "Number"
        },
        fontSize = 13.sp,
      )
      Icon(Icons.Default.ArrowDropDown, contentDescription = null)
    }

    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
    ) {
      CardStyle.entries.forEach { style ->
        DropdownMenuItem(onClick = {
          onCardStyleChanged(style)
          expanded = false
        }) {
          Text(
            when (style) {
              CardStyle.KANA -> "Kana"
              CardStyle.ENGLISH -> "English"
              CardStyle.NUMBER -> "Number"
            },
          )
        }
      }
    }
  }
}
