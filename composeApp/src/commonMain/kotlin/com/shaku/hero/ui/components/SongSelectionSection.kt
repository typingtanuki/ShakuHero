package com.shaku.hero.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.runtime.*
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
                    FilterCheckbox("meri notes", filters.enableMeriFilter) {
                        onFiltersChanged(filters.copy(enableMeriFilter = it))
                    }
                    FilterCheckbox("dai meri notes", filters.enableDaiMeriFilter) {
                        onFiltersChanged(filters.copy(enableDaiMeriFilter = it))
                    }
                    FilterCheckbox("Kan register", filters.enableKanFilter) {
                        onFiltersChanged(filters.copy(enableKanFilter = it))
                    }
                    FilterCheckbox("dai kan register", filters.enableDaiKanFilter) {
                        onFiltersChanged(filters.copy(enableDaiKanFilter = it))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier =
                Modifier
                    .fillMaxWidth()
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
private fun FilterCheckbox(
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
