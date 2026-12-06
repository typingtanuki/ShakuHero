package com.shaku.hero.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.AlertDialog
import androidx.compose.material.Button
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.RadioButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.shaku.hero.audio.TranscriptionLengthMode
import com.shaku.hero.data.MidiNoteSimplificationMode
import com.shaku.hero.data.MidiPitchFitMode
import com.shaku.hero.data.MidiTrackCandidate
import com.shaku.hero.data.MidiTrackRejection
import com.shaku.hero.data.SavedSongLoadIssueType
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.SongFilterCategory
import com.shaku.hero.data.SongSource
import com.shaku.hero.data.matchesSearchQuery
import com.shaku.hero.ui.toClipEntry
import com.shaku.hero.viewmodel.DifficultyFilters
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.path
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

internal fun List<ShakuhachiSong>.filterByMaximumStars(maximumStars: Int): List<ShakuhachiSong> =
  filter { song -> song.difficulty <= maximumStars }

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
  onClearError: () -> Unit,
) {
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()
  var showFilters by remember { mutableStateOf(false) }
  var maximumStars by remember { mutableStateOf(5) }
  var songSourceFilter by remember { mutableStateOf(SongSourceFilter.ALL) }
  var songToDelete by remember { mutableStateOf<ShakuhachiSong?>(null) }

  Column(modifier = Modifier.fillMaxWidth()) {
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
      maximumStars = maximumStars,
      onMaximumStarsChanged = { maximumStars = it },
      searchQuery = uiState.searchQuery,
      onSearchQueryChanged = onSearchQueryChanged,
      showFilters = showFilters,
      onShowFiltersChanged = { showFilters = it },
    )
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
  maximumStars: Int,
  onMaximumStarsChanged: (Int) -> Unit,
  searchQuery: String,
  onSearchQueryChanged: (String) -> Unit,
  showFilters: Boolean,
  onShowFiltersChanged: (Boolean) -> Unit,
) {
  var selectedVersionGroup by remember { mutableStateOf<SongVersionGroup?>(null) }
  var selectedCategories by remember { mutableStateOf(emptySet<SongFilterCategory>()) }
  val listState = rememberLazyListState()
  val listScope = rememberCoroutineScope()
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
          HoverTooltip("Filter songs") {
            IconButton(onClick = { onShowFiltersChanged(true) }) {
              Icon(Icons.Default.FilterList, contentDescription = "Filter")
            }
          }
        },
        expanded = showFilters,
        onExpandedChange = onShowFiltersChanged,
      ) {
        Text("Difficulty", modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        Text("Maximum stars", modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        (1..5).forEach { stars ->
          DropdownMenuItem(onClick = { onMaximumStarsChanged(stars) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              RadioButton(selected = maximumStars == stars, onClick = null)
              Text("Up to $stars ${if (stars == 1) "star" else "stars"}")
            }
          }
        }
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
        Text("Repertoire and school", modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        SongFilterCategory.entries.forEach { category ->
          HeroFilterCheckboxItem(category.label, category in selectedCategories) { checked ->
            selectedCategories =
              if (checked) {
                selectedCategories + category
              } else {
                selectedCategories - category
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
      placeholder = { Text("Search by title, artist, catalog, school, or century...") },
      leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
      singleLine = true,
    )

    Spacer(modifier = Modifier.height(8.dp))

    val visibleSavedSongs =
      if (sourceFilter.includesUserCreated) {
        savedSongs
          .filterByMaximumStars(maximumStars)
          .filter { song ->
            (searchQuery.isBlank() || song.matchesSearchQuery(searchQuery)) &&
              song.matchesSongCategories(selectedCategories)
          }.sortedBy { song -> song.title.lowercase() }
      } else {
        emptyList()
      }
    val visibleCatalogSongGroups =
      if (sourceFilter.includesBundled || sourceFilter.includesImported) {
        groupSongsByTitle(songs.filter(sourceFilter::includesCatalogSong))
          .mapNotNull { group ->
            val matchingVersions =
              group.versions.filterByMaximumStars(maximumStars).filter { song ->
                song.matchesSongCategories(selectedCategories)
              }
            if (matchingVersions.isEmpty()) {
              null
            } else {
              group.copy(versions = matchingVersions)
            }
          }.sortedBy { group -> group.title.lowercase() }
      } else {
        emptyList()
      }
    val savedSongHeaderCount = if (visibleSavedSongs.isEmpty()) 0 else 1
    val characterIndex =
      buildSongCharacterIndex(
        buildList {
          visibleSavedSongs.forEachIndexed { index, song ->
            add(SongIndexTarget(song.title, savedSongHeaderCount + index))
          }
          visibleCatalogSongGroups.forEachIndexed { index, group ->
            add(SongIndexTarget(group.title, savedSongHeaderCount + visibleSavedSongs.size + index))
          }
        },
      )

    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .weight(1f)
          .border(1.dp, MaterialTheme.colors.onSurface.copy(alpha = 0.2f), MaterialTheme.shapes.medium)
          .padding(4.dp),
    ) {
      LazyColumn(
        state = listState,
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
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
      if (characterIndex.isNotEmpty()) {
        SongCharacterIndexRail(
          entries = characterIndex,
          modifier = Modifier.fillMaxHeight().width(40.dp).padding(start = 4.dp),
          onSelect = { itemIndex -> listScope.launch { listState.animateScrollToItem(itemIndex) } },
        )
      }
    }
  }
  selectedVersionGroup?.let { group ->
    AlertDialog(
      onDismissRequest = { selectedVersionGroup = null },
      title = { Text("Select version: ${group.title}") },
      text = {
        LazyColumn(
          modifier = Modifier.heightIn(max = 360.dp),
          contentPadding = PaddingValues(4.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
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
private fun SongCharacterIndexRail(
  entries: List<SongCharacterIndexEntry>,
  modifier: Modifier = Modifier,
  onSelect: (Int) -> Unit,
) {
  LazyColumn(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
    contentPadding = PaddingValues(vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    items(entries, key = { entry -> entry.character }) { entry ->
      Text(
        text = entry.character,
        modifier =
          Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Jump to ${entry.character}") { onSelect(entry.itemIndex) }
            .padding(vertical = 4.dp)
            .heightIn(min = 32.dp),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.caption,
        maxLines = 1,
      )
    }
  }
}

internal enum class SongImportTab {
  STRING,
  FILE,
}

@Composable
fun songImportSection(
  uiState: SongImportUiState,
  previewState: SongPlaybackUiState,
  previewError: String?,
  errorTitle: String?,
  errorMessage: String?,
  onSongSelected: (ShakuhachiSong) -> Unit,
  onPreviewMidiTrack: (MidiTrackCandidate) -> Unit,
  onSongStringInputChanged: (String) -> Unit,
  onImportSongString: () -> Unit,
  onImportFile: (String, String) -> Unit,
  onLengthChanged: (ShakuhachiLength) -> Unit,
  onLengthModeChanged: (TranscriptionLengthMode) -> Unit,
  onMidiNoteSimplificationModeChanged: (MidiNoteSimplificationMode) -> Unit,
  onMidiPitchFitModeChanged: (MidiPitchFitMode) -> Unit,
  onUseCustomRange: (Boolean) -> Unit,
  onClearError: () -> Unit,
) {
  var selectedTab by remember { mutableStateOf(SongImportTab.STRING) }
  val launcher =
    rememberFilePickerLauncher(
      type = FileKitType.File("mid", "midi", "wav", "mp3"),
      onResult = { file ->
        if (file != null) onImportFile(file.path, file.name)
      },
    )

  Column(modifier = Modifier.fillMaxSize()) {
    TabRow(selectedTabIndex = selectedTab.ordinal) {
      SongImportTab.entries.forEach { tab ->
        Tab(
          selected = selectedTab == tab,
          onClick = { selectedTab = tab },
          text = { Text(if (tab == SongImportTab.STRING) "String" else "File") },
        )
      }
    }

    when (selectedTab) {
      SongImportTab.STRING ->
        importStringTab(
          input = uiState.songStringInput,
          onInputChanged = onSongStringInputChanged,
          onImport = onImportSongString,
          previewState = previewState,
          previewError = previewError,
        )

      SongImportTab.FILE ->
        importFileTab(
          importedTracks = uiState.importedMidiTracks,
          rejectedTracks = uiState.importedMidiRejections,
          previewingTrackId = uiState.previewingMidiTrackId,
          isImportingFile = uiState.isImportingFile,
          importedFileName = uiState.importedFileName,
          onImportClick = { launcher.launch() },
          onTrackSelected = onSongSelected,
          onPreviewTrack = onPreviewMidiTrack,
          selectedLength = uiState.selectedLength,
          onLengthChanged = onLengthChanged,
          lengthSelectionMode = uiState.lengthSelectionMode,
          onLengthModeChanged = onLengthModeChanged,
          midiNoteSimplificationMode = uiState.midiNoteSimplificationMode,
          onMidiNoteSimplificationModeChanged = onMidiNoteSimplificationModeChanged,
          midiPitchFitMode = uiState.midiPitchFitMode,
          onMidiPitchFitModeChanged = onMidiPitchFitModeChanged,
          onUseCustomRange = onUseCustomRange,
          hasCustomRange = uiState.customPitchRange != null,
          useCustomRange = uiState.useCustomRange,
        )
    }
  }

  if (errorTitle != null && errorMessage != null) {
    AlertDialog(
      onDismissRequest = onClearError,
      title = { Text(errorTitle) },
      text = { Text(errorMessage) },
      confirmButton = {
        TextButton(onClick = onClearError) {
          Text("OK")
        }
      },
    )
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
    NotationTextInput(
      value = input,
      onValueChange = onInputChanged,
      errorMessage = previewError,
      label = "Song String",
      placeholder = "Enter notation string...",
      modifier = Modifier.fillMaxWidth().weight(1f),
    )
    NotationTextError(
      errorMessage = previewError,
      modifier = Modifier.padding(horizontal = 8.dp),
    )
    Button(
      onClick = onImport,
      modifier = Modifier.fillMaxWidth().height(48.dp),
      enabled = previewState.songNotes.isNotEmpty() && previewError == null,
    ) {
      Text("Load Song")
    }
    SongNotationPreview(
      uiState = previewState,
      modifier = Modifier.fillMaxWidth().weight(2f),
    )
  }
}

@Composable
private fun importFileTab(
  importedTracks: List<MidiTrackCandidate>,
  rejectedTracks: List<MidiTrackRejection>,
  previewingTrackId: String?,
  isImportingFile: Boolean,
  importedFileName: String?,
  onImportClick: () -> Unit,
  onTrackSelected: (ShakuhachiSong) -> Unit,
  onPreviewTrack: (MidiTrackCandidate) -> Unit,
  selectedLength: ShakuhachiLength,
  onLengthChanged: (ShakuhachiLength) -> Unit,
  lengthSelectionMode: TranscriptionLengthMode,
  onLengthModeChanged: (TranscriptionLengthMode) -> Unit,
  midiNoteSimplificationMode: MidiNoteSimplificationMode,
  onMidiNoteSimplificationModeChanged: (MidiNoteSimplificationMode) -> Unit,
  midiPitchFitMode: MidiPitchFitMode,
  onMidiPitchFitModeChanged: (MidiPitchFitMode) -> Unit,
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
    if (isImportingFile) {
      Text(
        "Importing ${importedFileName ?: "file"}…",
        style = MaterialTheme.typography.caption,
      )
      LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
      Spacer(modifier = Modifier.height(8.dp))
    }

    HeroDropdown(
      label = "Audio length selection",
      options = TranscriptionLengthMode.entries,
      selected = lengthSelectionMode,
      onSelected = onLengthModeChanged,
      modifier = Modifier.fillMaxWidth(),
      optionToText = { mode ->
        if (mode == TranscriptionLengthMode.KNOWN_LENGTH) "Use selected length" else "Detect automatically"
      },
    )

    ShakuhachiLengthSelector(
      selectedLength = selectedLength,
      onLengthSelected = onLengthChanged,
      modifier = Modifier.fillMaxWidth(),
    )
    HeroDropdown(
      label = "MIDI note handling",
      options = MidiNoteSimplificationMode.entries,
      selected = midiNoteSimplificationMode,
      onSelected = onMidiNoteSimplificationModeChanged,
      modifier = Modifier.fillMaxWidth(),
      optionToText = { mode ->
        when (mode) {
          MidiNoteSimplificationMode.PRESERVE_ATTACKS -> "Preserve repeated attacks"
          MidiNoteSimplificationMode.MERGE_TOUCHING_REATTACKS -> "Merge touching repeated notes"
        }
      },
    )

    HeroDropdown(
      label = "MIDI flute fit",
      options = MidiPitchFitMode.entries,
      selected = midiPitchFitMode,
      onSelected = onMidiPitchFitModeChanged,
      modifier = Modifier.fillMaxWidth(),
      optionToText = { mode ->
        when (mode) {
          MidiPitchFitMode.BEST_FIT -> "Best fit across flute lengths"
          MidiPitchFitMode.SELECTED_LENGTH -> "Use selected Shakuhachi Length"
        }
      },
    )
    Text(
      "MIDI choices re-convert the current file. Preview a track before using it.",
      style = MaterialTheme.typography.caption,
    )

    CustomPitchRangeToggle(
      isAvailable = hasCustomRange,
      isEnabled = useCustomRange,
      onEnabledChange = onUseCustomRange,
    )

    Spacer(modifier = Modifier.height(16.dp))

    if (importedTracks.isNotEmpty()) {
      Text(
        "Imported Tracks",
        style = MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.Bold),
      )
      importedFileName?.let { fileName ->
        Text("Source file: $fileName", style = MaterialTheme.typography.caption)
      }
      Spacer(modifier = Modifier.height(8.dp))
      LazyColumn(
        modifier =
          Modifier
            .fillMaxWidth()
            .weight(1f)
            .border(1.dp, MaterialTheme.colors.onSurface.copy(alpha = 0.2f), MaterialTheme.shapes.medium),
        contentPadding = PaddingValues(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        itemsIndexed(importedTracks, key = { _, candidate -> candidate.song.id }) { index, candidate ->
          val song = candidate.song
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colors.onSurface.copy(alpha = 0.15f), MaterialTheme.shapes.small)
                .padding(8.dp),
          ) {
            if (index == 0) {
              Text(
                "Recommended",
                style = MaterialTheme.typography.caption.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colors.secondary,
              )
            }
            Text("${index + 1}. ${song.title} — ${song.versionLabel ?: "Track"}", style = MaterialTheme.typography.subtitle2)
            Text(candidate.recommendationReason, style = MaterialTheme.typography.caption)
            Text("Pitch-fit score: ${candidate.fitScore}", style = MaterialTheme.typography.caption)
            song.recommendedLength?.let { recommendedLength ->
              Text("Flute length: ${recommendedLength.value} shaku", style = MaterialTheme.typography.caption)
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.End,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              TextButton(onClick = { onPreviewTrack(candidate) }) {
                Text(if (previewingTrackId == song.id) "Stop preview" else "Preview track ${index + 1}")
              }
              TextButton(onClick = { onTrackSelected(song) }) {
                Text("Use track ${index + 1}")
              }
            }
          }
        }
        if (rejectedTracks.isNotEmpty()) {
          item {
            Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
              Text("Skipped tracks", style = MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.Bold))
              rejectedTracks.forEach { rejection ->
                Text("${rejection.trackLabel}: ${rejection.reason}", style = MaterialTheme.typography.caption)
              }
            }
          }
        }
      }
    }
  }
}
