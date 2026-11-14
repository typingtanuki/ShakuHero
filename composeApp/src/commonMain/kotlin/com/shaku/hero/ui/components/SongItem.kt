package com.shaku.hero.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.shaku.hero.data.ShakuhachiSong

/**
 * Individual song item
 */
@Composable
fun songItem(
  song: ShakuhachiSong,
  isSelected: Boolean,
  onClick: () -> Unit,
  onDelete: (() -> Unit)? = null,
  displayTitle: String = song.title,
  displayDifficulty: Int = song.difficulty,
  showRecommendedLength: Boolean = true,
) {
  val displayedDifficulty = displayDifficulty.coerceAtMost(5)
  val provenance =
    listOfNotNull(
      song.school?.takeIf { it.isNotBlank() }?.let { "School: $it" },
      song.catalog?.takeIf { it.isNotBlank() }?.let { "Catalog: $it" },
      song.artist?.takeIf { it.isNotBlank() && it != "Traditional / Anonymous" }?.let { "Artist: $it" },
      song.century?.takeIf { it.isNotBlank() }?.let { "Century: $it" },
    ).joinToString(" · ")

  Surface(
    color =
      if (isSelected) {
        MaterialTheme.colors.primary.copy(alpha = 0.1f)
      } else {
        MaterialTheme.colors.surface
      },
    shape = MaterialTheme.shapes.small,
    modifier =
      Modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(4.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(8.dp),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          displayTitle,
          style = MaterialTheme.typography.body1,
        )
        if (provenance.isNotEmpty()) {
          Text(
            provenance,
            style = MaterialTheme.typography.caption,
            color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f),
          )
        }
        if (showRecommendedLength && song.recommendedLength != null) {
          Text(
            "Best fit length: ${song.recommendedLength.value} shaku",
            style = MaterialTheme.typography.caption,
            color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f),
          )
        }
        Text(
          "Difficulty: $displayedDifficulty/5",
          style = MaterialTheme.typography.caption,
          color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f),
        )
      }

      if (onDelete != null) {
        HoverTooltip("Delete ${song.title}") {
          IconButton(onClick = onDelete) {
            Icon(Icons.Default.Delete, contentDescription = "Delete ${song.title}")
          }
        }
      }

      Text(
        "★".repeat(displayedDifficulty),
        style = MaterialTheme.typography.caption,
        color = Color(0xFFFFD700),
        modifier = Modifier.align(Alignment.Top),
      )
    }
  }
}
