package com.shaku.hero.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.Checkbox
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.viewmodel.DifficultyFilters

/**
 * Song selection section
 */
@Composable
fun songSelectionSection(
  songs: List<ShakuhachiSong>,
  selectedSong: ShakuhachiSong?,
  onSongSelected: (ShakuhachiSong) -> Unit,
  filters: DifficultyFilters,
  onFiltersChanged: (DifficultyFilters) -> Unit,
  searchQuery: String,
  onSearchQueryChanged: (String) -> Unit,
) {
  var showFilters by remember { mutableStateOf(false) }

  Column(
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        "Select a Song",
        style = MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.Bold),
      )

      Box {
        IconButton(onClick = { showFilters = true }) {
          Icon(Icons.Default.FilterList, contentDescription = "Filter")
        }

        DropdownMenu(
          expanded = showFilters,
          onDismissRequest = { showFilters = false },
        ) {
          filterCheckbox("meri notes", filters.enableMeriFilter) {
            onFiltersChanged(filters.copy(enableMeriFilter = it))
          }
          filterCheckbox("dai meri notes", filters.enableDaiMeriFilter) {
            onFiltersChanged(filters.copy(enableDaiMeriFilter = it))
          }
          filterCheckbox("Kan register", filters.enableKanFilter) {
            onFiltersChanged(filters.copy(enableKanFilter = it))
          }
          filterCheckbox("dai kan register", filters.enableDaiKanFilter) {
            onFiltersChanged(filters.copy(enableDaiKanFilter = it))
          }
        }
      }
    }

    OutlinedTextField(
      value = searchQuery,
      onValueChange = onSearchQueryChanged,
      modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
      placeholder = { Text("Search by title...") },
      leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
      singleLine = true,
    )

    Spacer(modifier = Modifier.height(8.dp))

    LazyColumn(
      modifier =
        Modifier
          .fillMaxWidth()
          .weight(1f)
          .border(1.dp, MaterialTheme.colors.onSurface.copy(alpha = 0.2f), MaterialTheme.shapes.medium),
    ) {
      items(songs) { song ->
        songItem(
          song = song,
          isSelected = song == selectedSong,
          onClick = { onSongSelected(song) },
        )
      }
    }
  }
}

@Composable
private fun filterCheckbox(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  DropdownMenuItem(onClick = { onCheckedChange(!checked) }) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Checkbox(checked = checked, onCheckedChange = null)
      Spacer(modifier = Modifier.width(8.dp))
      Text(label)
    }
  }
}
