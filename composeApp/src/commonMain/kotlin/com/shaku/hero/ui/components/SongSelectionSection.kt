package com.shaku.hero.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.AlertDialog
import androidx.compose.material.Button
import androidx.compose.material.Checkbox
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Tab
import androidx.compose.material.TabRow
import androidx.compose.material.Text
import androidx.compose.material.TextButton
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
import com.shaku.hero.viewmodel.HeroUiState
import com.shaku.hero.viewmodel.SongSelectionTab
import io.github.vinceglb.filekit.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.core.PickerType

/**
 * Song selection section
 */
@Composable
fun songSelectionSection(
  uiState: HeroUiState,
  onSongSelected: (ShakuhachiSong) -> Unit,
  onFiltersChanged: (DifficultyFilters) -> Unit,
  onSearchQueryChanged: (String) -> Unit,
  onTabSelected: (SongSelectionTab) -> Unit,
  onSongStringInputChanged: (String) -> Unit,
  onImportSongString: () -> Unit,
  onImportMidiFile: (String) -> Unit,
  onClearError: () -> Unit,
) {
  var showFilters by remember { mutableStateOf(false) }

  val launcher =
    rememberFilePickerLauncher(
      type = PickerType.File(extensions = listOf("mid")),
      onResult = { file ->
        file?.path?.let { onImportMidiFile(it) }
      },
    )

  Column(
    modifier = Modifier.fillMaxWidth(),
  ) {
    TabRow(selectedTabIndex = uiState.selectedTab.ordinal) {
      SongSelectionTab.entries.forEach { tab ->
        Tab(
          selected = uiState.selectedTab == tab,
          onClick = { onTabSelected(tab) },
          text = {
            Text(
              when (tab) {
                SongSelectionTab.LIST -> "Songs"
                SongSelectionTab.IMPORT_STRING -> "String"
                SongSelectionTab.IMPORT_MIDI -> "MIDI"
              },
            )
          },
        )
      }
    }

    Spacer(modifier = Modifier.height(8.dp))

    when (uiState.selectedTab) {
      SongSelectionTab.LIST -> {
        songListTab(
          songs = uiState.availableSongs,
          selectedSong = uiState.selectedSong,
          onSongSelected = onSongSelected,
          filters = uiState.filters,
          onFiltersChanged = onFiltersChanged,
          searchQuery = uiState.searchQuery,
          onSearchQueryChanged = onSearchQueryChanged,
          showFilters = showFilters,
          onShowFiltersChanged = { showFilters = it },
        )
      }

      SongSelectionTab.IMPORT_STRING -> {
        importStringTab(
          input = uiState.songStringInput,
          onInputChanged = onSongStringInputChanged,
          onImport = onImportSongString,
        )
      }

      SongSelectionTab.IMPORT_MIDI -> {
        importMidiTab(
          importedTracks = uiState.importedMidiTracks,
          onImportClick = { launcher.launch() },
          onTrackSelected = onSongSelected,
        )
      }
    }
  }

  if (uiState.errorTitle != null && uiState.errorMessage != null) {
    AlertDialog(
      onDismissRequest = onClearError,
      title = { Text(uiState.errorTitle) },
      text = { Text(uiState.errorMessage) },
      confirmButton = {
        TextButton(onClick = onClearError) {
          Text("OK")
        }
      },
    )
  }
}

@Composable
private fun songListTab(
  songs: List<ShakuhachiSong>,
  selectedSong: ShakuhachiSong?,
  onSongSelected: (ShakuhachiSong) -> Unit,
  filters: DifficultyFilters,
  onFiltersChanged: (DifficultyFilters) -> Unit,
  searchQuery: String,
  onSearchQueryChanged: (String) -> Unit,
  showFilters: Boolean,
  onShowFiltersChanged: (Boolean) -> Unit,
) {
  Column(modifier = Modifier.fillMaxSize()) {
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
        IconButton(onClick = { onShowFiltersChanged(true) }) {
          Icon(Icons.Default.FilterList, contentDescription = "Filter")
        }

        DropdownMenu(
          expanded = showFilters,
          onDismissRequest = { onShowFiltersChanged(false) },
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
private fun importStringTab(
  input: String,
  onInputChanged: (String) -> Unit,
  onImport: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxSize().padding(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    OutlinedTextField(
      value = input,
      onValueChange = onInputChanged,
      modifier = Modifier.fillMaxWidth().weight(1f),
      label = { Text("Song String") },
      placeholder = { Text("Enter notation string...") },
    )
    Spacer(modifier = Modifier.height(16.dp))
    Button(
      onClick = onImport,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text("Load Song")
    }
  }
}

@Composable
private fun importMidiTab(
  importedTracks: List<ShakuhachiSong>,
  onImportClick: () -> Unit,
  onTrackSelected: (ShakuhachiSong) -> Unit,
) {
  Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
    Button(
      onClick = onImportClick,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text("Import MIDI File")
    }

    Spacer(modifier = Modifier.height(16.dp))

    if (importedTracks.isNotEmpty()) {
      Text(
        "Imported Tracks",
        style = MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.Bold),
      )
      Spacer(modifier = Modifier.height(8.dp))
      LazyColumn(
        modifier =
          Modifier
            .fillMaxWidth()
            .weight(1f)
            .border(1.dp, MaterialTheme.colors.onSurface.copy(alpha = 0.2f), MaterialTheme.shapes.medium),
      ) {
        items(importedTracks) { song ->
          songItem(
            song = song,
            isSelected = false,
            onClick = { onTrackSelected(song) },
          )
        }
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
