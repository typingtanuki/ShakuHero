package com.shaku.hero.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.AlertDialog
import androidx.compose.material.Button
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.LinearProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shaku.hero.data.GuidedExerciseCatalog
import com.shaku.hero.data.SavedSongLoadIssueType
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.SongSource
import com.shaku.hero.data.matchesSearchQuery
import com.shaku.hero.ui.toClipEntry
import com.shaku.hero.viewmodel.DifficultyFilters
import com.shaku.hero.viewmodel.SongSelectionTab
import io.github.vinceglb.filekit.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.core.PickerType
import kotlinx.coroutines.launch

internal enum class SongSourceFilter(
  val label: String,
  val includesBundled: Boolean,
  val includesImported: Boolean,
  val includesUserCreated: Boolean,
) {
  ALL("All songs", includesBundled = true, includesImported = true, includesUserCreated = true),
  BUNDLED("Bundled", includesBundled = true, includesImported = false, includesUserCreated = false),
  IMPORTED("Import", includesBundled = false, includesImported = true, includesUserCreated = false),
  USER_CREATED("User-created", includesBundled = false, includesImported = false, includesUserCreated = true),
  ;

  fun includesCatalogSong(song: ShakuhachiSong): Boolean =
    (includesBundled && song.source == SongSource.BUNDLED) ||
      (includesImported && song.source == SongSource.IMPORTED)
}

/**
 * Song selection section
 */
@Composable
fun songSelectionSection(
  uiState: SongSelectionUiState,
  onSongSelected: (ShakuhachiSong) -> Unit,
  onDeleteSavedSong: (String) -> Unit,
  onFiltersChanged: (DifficultyFilters) -> Unit,
  onSearchQueryChanged: (String) -> Unit,
  onTabSelected: (SongSelectionTab) -> Unit,
  onSongStringInputChanged: (String) -> Unit,
  onImportSongString: () -> Unit,
  notationPreviewState: SongPlaybackUiState,
  notationPreviewError: String?,
  onImportFile: (String, String) -> Unit,
  onImportScoreImage: (ByteArray, String) -> Unit,
  selectedLength: ShakuhachiLength,
  onLengthChanged: (ShakuhachiLength) -> Unit,
  onUseCustomRange: (Boolean) -> Unit,
  onClearError: () -> Unit,
) {
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()
  var showFilters by remember { mutableStateOf(false) }
  var songSourceFilter by remember { mutableStateOf(SongSourceFilter.ALL) }
  var songToDelete by remember { mutableStateOf<ShakuhachiSong?>(null) }
  var imageReadError by remember { mutableStateOf<String?>(null) }

  val launcher =
    rememberFilePickerLauncher(
      type = PickerType.File(extensions = listOf("mid", "midi", "wav", "mp3")),
      onResult = { file ->
        file?.path?.let { path -> onImportFile(path, file.name) }
      },
    )

  val scoreImageLauncher =
    rememberFilePickerLauncher(
      type = PickerType.File(extensions = listOf("jpg", "jpeg", "png")),
      onResult = { file ->
        if (file != null) {
          scope.launch {
            runCatching { file.readBytes() }
              .onSuccess { imageBytes ->
                imageReadError = null
                onImportScoreImage(imageBytes, file.name)
              }.onFailure { error -> imageReadError = error.message ?: "Could not read the selected image." }
          }
        }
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
                SongSelectionTab.GUIDED_EXERCISES -> "Guided"
                SongSelectionTab.IMPORT_STRING -> "String"
                SongSelectionTab.IMPORT_FILE -> "File"
                SongSelectionTab.IMPORT_SCORE -> "Score"
              },
            )
          },
        )
      }
    }

    Spacer(modifier = Modifier.height(8.dp))

    uiState.midiLoadProgress?.let { progress ->
      Text("Loading ${progress.first} (${progress.second}/${progress.third})")
      LinearProgressIndicator(
        progress = progress.second.toFloat() / progress.third.coerceAtLeast(1),
        modifier = Modifier.fillMaxWidth(),
      )
    }

    uiState.savedSongLoadIssues.forEach { issue ->
      Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
        val reason = if (issue.type == SavedSongLoadIssueType.READ_ERROR) "could not be read" else "contains invalid song data"
        Text("${issue.fileName} $reason. The original file has been kept.")
        issue.rawContent?.let { rawContent ->
          TextButton(
            onClick = {
              scope.launch { clipboard.setClipEntry(rawContent.toClipEntry()) }
            },
          ) {
            Text("Copy original contents")
          }
        }
      }
    }

    when (uiState.selectedTab) {
      SongSelectionTab.LIST -> {
        songListTab(
          songs = uiState.availableSongs,
          savedSongs = uiState.savedSongs,
          sourceFilter = songSourceFilter,
          onSourceFilterChanged = { songSourceFilter = it },
          selectedSong = uiState.selectedSong,
          onSongSelected = onSongSelected,
          onDeleteSavedSong = { songToDelete = it },
          filters = uiState.filters,
          onFiltersChanged = onFiltersChanged,
          searchQuery = uiState.searchQuery,
          onSearchQueryChanged = onSearchQueryChanged,
          showFilters = showFilters,
          onShowFiltersChanged = { showFilters = it },
        )
      }

      SongSelectionTab.GUIDED_EXERCISES -> {
        guidedExercisesTab(
          selectedSong = uiState.selectedSong,
          onSongSelected = onSongSelected,
        )
      }

      SongSelectionTab.IMPORT_STRING -> {
        importStringTab(
          input = uiState.songStringInput,
          onInputChanged = onSongStringInputChanged,
          onImport = onImportSongString,
          previewState = notationPreviewState,
          previewError = notationPreviewError,
        )
      }

      SongSelectionTab.IMPORT_FILE -> {
        importFileTab(
          importedTracks = uiState.importedMidiTracks,
          onImportClick = { launcher.launch() },
          onTrackSelected = onSongSelected,
          selectedLength = selectedLength,
          onLengthChanged = onLengthChanged,
          onUseCustomRange = onUseCustomRange,
          hasCustomRange = uiState.customPitchRange != null,
          useCustomRange = uiState.useCustomRange,
        )
      }

      SongSelectionTab.IMPORT_SCORE -> {
        printedScoreImportTab(
          isRecognizing = uiState.isRecognizingScore,
          errorMessage = imageReadError,
          onImportClick = { scoreImageLauncher.launch() },
        )
      }
    }
  }

  songToDelete?.let { song ->
    AlertDialog(
      onDismissRequest = { songToDelete = null },
      title = { Text("Delete saved song?") },
      text = { Text("${song.title} will be removed from this device.") },
      confirmButton = {
        TextButton(
          onClick = {
            onDeleteSavedSong(song.id)
            songToDelete = null
          },
        ) {
          Text("Delete")
        }
      },
      dismissButton = {
        TextButton(onClick = { songToDelete = null }) {
          Text("Cancel")
        }
      },
    )
  }

  if (uiState.errorTitle != null && uiState.errorMessage != null) {
    AlertDialog(
      onDismissRequest = onClearError,
      title = { Text(uiState.errorTitle!!) },
      text = { Text(uiState.errorMessage!!) },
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
  savedSongs: List<ShakuhachiSong>,
  sourceFilter: SongSourceFilter,
  onSourceFilterChanged: (SongSourceFilter) -> Unit,
  selectedSong: ShakuhachiSong?,
  onSongSelected: (ShakuhachiSong) -> Unit,
  onDeleteSavedSong: (ShakuhachiSong) -> Unit,
  filters: DifficultyFilters,
  onFiltersChanged: (DifficultyFilters) -> Unit,
  searchQuery: String,
  onSearchQueryChanged: (String) -> Unit,
  showFilters: Boolean,
  onShowFiltersChanged: (Boolean) -> Unit,
) {
  var selectedVersionGroup by remember { mutableStateOf<SongVersionGroup?>(null) }
  var selectedCatalogs by remember { mutableStateOf(emptySet<String>()) }
  var selectedSchools by remember { mutableStateOf(emptySet<String>()) }
  val catalogOptions = ((songs + savedSongs).mapNotNull { it.catalog } + selectedCatalogs).distinct().sorted()
  val schoolOptions = ((songs + savedSongs).mapNotNull { it.school } + selectedSchools).distinct().sorted()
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

      HeroFilterDropdown(
        label = {
          IconButton(onClick = { onShowFiltersChanged(true) }) {
            Icon(Icons.Default.FilterList, contentDescription = "Filter")
          }
        },
        expanded = showFilters,
        onExpandedChange = onShowFiltersChanged,
      ) {
        Text("Difficulty", modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        HeroFilterCheckboxItem("meri notes", filters.enableMeriFilter) {
          onFiltersChanged(filters.copy(enableMeriFilter = it))
        }
        HeroFilterCheckboxItem("dai meri notes", filters.enableDaiMeriFilter) {
          onFiltersChanged(filters.copy(enableDaiMeriFilter = it))
        }
        HeroFilterCheckboxItem("Kan register", filters.enableKanFilter) {
          onFiltersChanged(filters.copy(enableKanFilter = it))
        }
        HeroFilterCheckboxItem("dai kan register", filters.enableDaiKanFilter) {
          onFiltersChanged(filters.copy(enableDaiKanFilter = it))
        }
        if (catalogOptions.isNotEmpty()) {
          Text("Catalog", modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
          catalogOptions.forEach { catalog ->
            HeroFilterCheckboxItem(catalog, catalog in selectedCatalogs) { checked ->
              selectedCatalogs =
                if (checked) {
                  selectedCatalogs + catalog
                } else {
                  selectedCatalogs - catalog
                }
            }
          }
        }
        Text("School", modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        if (schoolOptions.isEmpty()) {
          Text(
            "No school metadata",
            style = MaterialTheme.typography.caption,
            color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
          )
        } else {
          schoolOptions.forEach { school ->
            HeroFilterCheckboxItem(school, school in selectedSchools) { checked ->
              selectedSchools =
                if (checked) {
                  selectedSchools + school
                } else {
                  selectedSchools - school
                }
            }
          }
        }
      }
    }

    HeroDropdown(
      label = "Show",
      options = SongSourceFilter.entries,
      selected = sourceFilter,
      onSelected = onSourceFilterChanged,
      modifier = Modifier.fillMaxWidth(),
      optionToText = { it.label },
    )

    OutlinedTextField(
      value = searchQuery,
      onValueChange = onSearchQueryChanged,
      modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
      placeholder = { Text("Search by title, artist, catalog, or century...") },
      leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
      singleLine = true,
    )

    Spacer(modifier = Modifier.height(8.dp))

    val visibleSavedSongs =
      if (sourceFilter.includesUserCreated) {
        savedSongs.filter { song ->
          (searchQuery.isBlank() || song.matchesSearchQuery(searchQuery)) &&
            song.matchesSongFacetFilters(selectedCatalogs, selectedSchools)
        }
      } else {
        emptyList()
      }
    val visibleCatalogSongGroups =
      if (sourceFilter.includesBundled || sourceFilter.includesImported) {
        groupSongsByTitle(songs.filter(sourceFilter::includesCatalogSong)).mapNotNull { group ->
          val matchingVersions =
            group.versions.filter { song ->
              song.matchesSongFacetFilters(selectedCatalogs, selectedSchools)
            }
          if (matchingVersions.isEmpty()) {
            null
          } else {
            group.copy(versions = matchingVersions)
          }
        }
      } else {
        emptyList()
      }

    LazyColumn(
      modifier =
        Modifier
          .fillMaxWidth()
          .weight(1f)
          .border(1.dp, MaterialTheme.colors.onSurface.copy(alpha = 0.2f), MaterialTheme.shapes.medium),
    ) {
      if (visibleSavedSongs.isNotEmpty()) {
        item {
          Text(
            "Saved songs",
            style = MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }
        items(visibleSavedSongs, key = { it.id }) { song ->
          songItem(
            song = song,
            isSelected = song == selectedSong,
            onClick = { onSongSelected(song) },
            onDelete = { onDeleteSavedSong(song) },
          )
        }
      }
      items(visibleCatalogSongGroups, key = { "catalog:${it.title}" }) { group ->
        val onlyVersion = group.versions.singleOrNull()
        songItem(
          song = group.versions.first(),
          isSelected = selectedSong != null && selectedSong in group.versions,
          onClick = {
            if (onlyVersion == null) {
              selectedVersionGroup = group
            } else {
              onSongSelected(onlyVersion)
            }
          },
          displayTitle = group.title,
          displayDifficulty = group.lowestDifficulty,
          showRecommendedLength = false,
        )
      }
    }
  }
  selectedVersionGroup?.let { group ->
    AlertDialog(
      onDismissRequest = { selectedVersionGroup = null },
      title = { Text("Select version: ${group.title}") },
      text = {
        LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
          items(group.versions, key = { it.id }) { version ->
            songItem(
              song = version,
              isSelected = version == selectedSong,
              onClick = {
                onSongSelected(version)
                selectedVersionGroup = null
              },
              displayTitle = version.versionLabel ?: "Version",
              showRecommendedLength = false,
            )
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { selectedVersionGroup = null }) {
          Text("Cancel")
        }
      },
    )
  }
}

@Composable
private fun guidedExercisesTab(
  selectedSong: ShakuhachiSong?,
  onSongSelected: (ShakuhachiSong) -> Unit,
) {
  Column(modifier = Modifier.fillMaxSize().padding(8.dp)) {
    Text(
      "Choose an exercise, then follow its instruction while playing along.",
      style = MaterialTheme.typography.caption,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    )
    LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
      items(GuidedExerciseCatalog.exercises) { exercise ->
        Column {
          songItem(
            song = exercise,
            isSelected = exercise == selectedSong,
            onClick = { onSongSelected(exercise) },
          )
          Text(
            exercise.practiceTip.orEmpty(),
            style = MaterialTheme.typography.caption,
            color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun importStringTab(
  input: String,
  onInputChanged: (String) -> Unit,
  onImport: () -> Unit,
  previewState: SongPlaybackUiState,
  previewError: String?,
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
      isError = previewError != null,
    )
    if (previewError != null) {
      Text(
        previewError,
        color = MaterialTheme.colors.error,
        style = MaterialTheme.typography.caption,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
      )
    }
    Button(
      onClick = onImport,
      modifier = Modifier.fillMaxWidth().height(48.dp),
      enabled = previewState.songNotes.isNotEmpty() && previewError == null,
    ) {
      Text("Load Song")
    }
    SongNotationDisplay(
      uiState = previewState,
      onNoteClick = {},
      modifier = Modifier.fillMaxWidth().weight(2f),
    )
  }
}

@Composable
private fun importFileTab(
  importedTracks: List<ShakuhachiSong>,
  onImportClick: () -> Unit,
  onTrackSelected: (ShakuhachiSong) -> Unit,
  selectedLength: ShakuhachiLength,
  onLengthChanged: (ShakuhachiLength) -> Unit,
  onUseCustomRange: (Boolean) -> Unit,
  hasCustomRange: Boolean,
  useCustomRange: Boolean,
) {
  Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
    Button(
      onClick = onImportClick,
      modifier = Modifier.fillMaxWidth().height(48.dp),
    ) {
      Text("Import File")
    }

    Spacer(modifier = Modifier.height(16.dp))

    // Shakuhachi length selector (used for audio transcription)
    HeroDropdown(
      label = "Shakuhachi Length",
      options = ShakuhachiLength.allLengths,
      selected = selectedLength,
      onSelected = onLengthChanged,
      modifier = Modifier.fillMaxWidth(),
      optionToText = { "${it.value} shaku" },
    )

    if (hasCustomRange) {
      androidx.compose.material.TextButton(onClick = { onUseCustomRange(!useCustomRange) }) {
        Text(if (useCustomRange) "Using custom range" else "Use custom tuning range")
      }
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
private fun printedScoreImportTab(
  isRecognizing: Boolean,
  errorMessage: String?,
  onImportClick: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxSize().padding(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      "Import a printed vertical Kinko-kana score image. OCR estimates notes and registers only; review them and enter rhythm manually or align a WAV/MP3 recording.",
      style = MaterialTheme.typography.body2,
    )
    Spacer(modifier = Modifier.height(16.dp))
    if (errorMessage != null) {
      Text(
        errorMessage,
        color = MaterialTheme.colors.error,
        style = MaterialTheme.typography.caption,
      )
    }
    Button(
      onClick = onImportClick,
      enabled = !isRecognizing,
      modifier = Modifier.fillMaxWidth().height(48.dp),
    ) {
      Text(if (isRecognizing) "Recognizing…" else "Choose score image")
    }
  }
}
