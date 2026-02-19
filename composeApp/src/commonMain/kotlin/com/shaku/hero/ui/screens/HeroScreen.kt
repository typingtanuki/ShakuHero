package com.shaku.hero.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.AlertDialog
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedButton
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.TonePlayerFactory
import com.shaku.hero.data.HoleState
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import com.shaku.hero.viewmodel.HeroViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf

/**
 * Hero screen with song selection and playback
 */
@Composable
fun HeroScreen(
    onBack: () -> Unit,
    audioCapture: AudioCapture,
    viewModel: HeroViewModel = remember { HeroViewModel(audioCapture, TonePlayerFactory.create()) },
) {
    val uiState by viewModel.uiState.collectAsState()

    // Clean up when screen is disposed (e.g., navigating away)
    DisposableEffect(Unit) {
        onDispose {
            viewModel.cleanup()
        }
    }

    // Main layout: 2 rows - settings at top, song at bottom
    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        // TOP ROW: User Settings
        HeroSettingsSection(
            selectedLength = uiState.selectedLength,
            selectedRegister = uiState.selectedRegister,
            onLengthChanged = { length ->
                viewModel.setLength(length)
            },
            onRegisterChanged = { register ->
                viewModel.setRegister(register)
            },
        )

        // BOTTOM ROW: The Song (horizontal note list)
        Box(
            modifier = Modifier.weight(1f),
        ) {
            when {
                uiState.showSongSelection -> {
                    SongSelectionSection(
                        songs = uiState.availableSongs,
                        selectedSong = uiState.selectedSong,
                        onSongSelected = { song ->
                            viewModel.selectSong(song)
                        },
                        onListen = {
                            viewModel.playSongByMachine()
                        },
                        onPractice = {
                            viewModel.startPlaying()
                        },
                    )
                }

                uiState.showSongPlayback && uiState.selectedSong != null -> {
                    SongPlaybackSection(
                        songNotes = uiState.songNotes,
                        currentNoteIndex = uiState.currentNoteIndex,
                        isListening = uiState.isListening,
                        lastDetectedPitch = uiState.lastDetectedPitch,
                        pitchProximity = uiState.pitchProximity,
                        onBackToSelection = {
                            viewModel.backToSelection()
                        },
                    )
                }
            }
        }

        // Progress bar at the very bottom
        if (uiState.showSongPlayback && uiState.selectedSong != null) {
            SongProgressBar(
                currentNoteIndex = uiState.currentNoteIndex,
                totalNotes = uiState.totalNotes,
            )
        }
    }

    // Permission dialog
    if (uiState.showPermissionDialog) {
        PermissionDialog(
            onRequestPermission = {
                viewModel.requestMicrophonePermission()
            },
            onDismiss = {
                viewModel.dismissPermissionDialog()
            },
        )
    }
}

/**
 * Song selection section
 */
@Composable
fun SongSelectionSection(
    songs: List<ShakuhachiSong>,
    selectedSong: ShakuhachiSong?,
    onSongSelected: (ShakuhachiSong) -> Unit,
    onListen: () -> Unit,
    onPractice: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            "Select a Song",
            style = MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.Bold),
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Song list - separate regular songs and MIDI songs
        LazyColumn(
            modifier =
                Modifier
                    .height(200.dp)
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colors.onSurface.copy(alpha = 0.2f), MaterialTheme.shapes.medium),
        ) {
            // Regular songs (non-MIDI)
            val regularSongs = songs.filter { !it.id.startsWith("midi_") }
            if (regularSongs.isNotEmpty()) {
                items(regularSongs) { song ->
                    SongItem(
                        song = song,
                        isSelected = song == selectedSong,
                        onClick = { onSongSelected(song) },
                    )
                }
            }

            // MIDI songs (at the bottom)
            val midiSongs = songs.filter { it.id.startsWith("midi_") }
            if (midiSongs.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "MIDI Songs",
                        style = MaterialTheme.typography.caption,
                        color = MaterialTheme.colors.secondary,
                        modifier = Modifier.padding(start = 16.dp, top = 8.dp),
                    )
                }
                items(midiSongs) { song ->
                    SongItem(
                        song = song,
                        isSelected = song == selectedSong,
                        onClick = { onSongSelected(song) },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Selected song details
        selectedSong?.let { song ->
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
            ) {
                Text(
                    song.title,
                    style = MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.Bold),
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    song.description,
                    style = MaterialTheme.typography.body2,
                    color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f),
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    "Difficulty: ${"★".repeat(song.difficulty)}${"☆".repeat(5 - song.difficulty)}",
                    style = MaterialTheme.typography.caption,
                    color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f),
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Notation display removed
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Listen and Practice buttons side by side
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Button(
                onClick = onListen,
                enabled = selectedSong != null,
                modifier = Modifier.weight(1f),
                colors =
                    ButtonDefaults.buttonColors(
                        backgroundColor = MaterialTheme.colors.primary,
                        contentColor = Color.White,
                        disabledBackgroundColor = MaterialTheme.colors.primary.copy(alpha = 0.3f),
                    ),
            ) {
                Icon(Icons.Default.MusicNote, contentDescription = "Listen")
                Spacer(modifier = Modifier.width(8.dp))
                Text("Listen")
            }
            Button(
                onClick = onPractice,
                enabled = selectedSong != null,
                modifier = Modifier.weight(1f),
                colors =
                    ButtonDefaults.buttonColors(
                        backgroundColor = MaterialTheme.colors.secondary,
                        contentColor = Color.White,
                        disabledBackgroundColor = MaterialTheme.colors.secondary.copy(alpha = 0.3f),
                    ),
            ) {
                Icon(Icons.Default.Star, contentDescription = "Practice")
                Spacer(modifier = Modifier.width(8.dp))
                Text("Practice")
            }
        }
    }
}

/**
 * Individual song item
 */
@Composable
fun SongItem(
    song: ShakuhachiSong,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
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
            Icon(
                if (song.traditional) Icons.Default.Star else Icons.Default.MusicNote,
                contentDescription = if (song.traditional) "Traditional" else "Practice",
                tint = if (song.traditional) MaterialTheme.colors.secondary else MaterialTheme.colors.primary,
                modifier = Modifier.size(20.dp),
            )

            Spacer(modifier = Modifier.width(8.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    song.title,
                    style = MaterialTheme.typography.body1,
                )
                Text(
                    "Difficulty: ${song.difficulty}/5",
                    style = MaterialTheme.typography.caption,
                    color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f),
                )
            }

            Text(
                "★".repeat(song.difficulty),
                style = MaterialTheme.typography.caption,
                color = Color(0xFFFFD700), // Gold color
            )
        }
    }
}

/**
 * Song playback section - horizontal note list
 */
@Composable
fun SongPlaybackSection(
    songNotes: List<ShakuhachiNoteWithRegister>,
    currentNoteIndex: Int,
    isListening: Boolean,
    lastDetectedPitch: Pair<String, Float>?,
    pitchProximity: Float,
    onBackToSelection: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        // Header with back button and song info
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
        ) {
            IconButton(onClick = onBackToSelection) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to selection")
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                "${currentNoteIndex + 1}/${songNotes.size} notes",
                style = MaterialTheme.typography.caption,
                color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f),
            )
        }

        // Horizontal note list - fills the available space
        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
        ) {
            HorizontalNoteList(
                songNotes = songNotes,
                currentNoteIndex = currentNoteIndex,
            )
        }

        // Pitch detection feedback at the bottom of the note list area
        if (isListening) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
            ) {
                Text("Listening for pitch...", style = MaterialTheme.typography.body2)

                Spacer(modifier = Modifier.height(8.dp))

                lastDetectedPitch?.let { (noteName, frequency) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Detected: $noteName (${frequency.toInt()} Hz)", style = MaterialTheme.typography.body1)

                        Spacer(modifier = Modifier.height(8.dp))

                        // Pitch proximity indicator
                        CircularProgressIndicator(
                            progress = pitchProximity,
                            modifier = Modifier.size(60.dp),
                            color =
                                when {
                                    pitchProximity > 0.8f -> Color.Green
                                    pitchProximity > 0.5f -> Color.Yellow
                                    else -> Color.Red
                                },
                            strokeWidth = 6.dp,
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            when {
                                pitchProximity > 0.8f -> "Perfect!"
                                pitchProximity > 0.5f -> "Close"
                                else -> "Try again"
                            },
                            style = MaterialTheme.typography.caption,
                        )
                    }
                } ?: run {
                    CircularProgressIndicator(modifier = Modifier.size(32.dp))
                    Text("Detecting pitch...", style = MaterialTheme.typography.caption)
                }
            }
        }
    }
}

/**
 * Horizontal list of notes that displays current and next notes larger
 */
@Composable
fun HorizontalNoteList(
    songNotes: List<ShakuhachiNoteWithRegister>,
    currentNoteIndex: Int,
) {
    // Always hide notes that have already been played (both in listen and practice mode)
    val visibleNotes = songNotes.drop(currentNoteIndex)

    val scrollState = rememberScrollState()

    Row(
        modifier =
            Modifier
                .horizontalScroll(scrollState),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        visibleNotes.forEachIndexed { index, note ->
            val isCurrent = (index == 0) // Middle position is current
            val isNext = (index == 1) // Position after current is next

            NoteCard(
                note = note,
                isCurrent = isCurrent,
                isNext = isNext,
                modifier = Modifier.width(50.dp),
            )
        }
    }
}

/**
 * Individual note card with hole states
 */
@Composable
fun NoteCard(
    note: ShakuhachiNoteWithRegister,
    isCurrent: Boolean,
    isNext: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxSize(),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = modifier,
        ) {
            // Note name and register indicator
            Text(
                note.note.label,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color =
                    when {
                        isCurrent -> MaterialTheme.colors.primary
                        isNext -> MaterialTheme.colors.secondary
                        else -> MaterialTheme.colors.onSurface.copy(alpha = 0.7f)
                    },
                minLines = 3,
            )
        }
        // Show register if not OTSU
        if (note.register != com.shaku.hero.data.ShakuhachiRegister.OTSU) {
            Text(
                "(${note.register.label})",
                fontSize = 12.sp,
                color = MaterialTheme.colors.secondary,
            )
        }

        Spacer(modifier = Modifier.size(10.dp))

        // Hole states - displayed vertically
        note.note.holeStates.forEach { holeState ->
            HoleIndicator(holeState)
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

/**
 * Hole state indicator (circle, filled circle, or partially filled)
 */
@Composable
fun HoleIndicator(state: HoleState) {
    val color = MaterialTheme.colors.onSurface.copy(alpha = 0.8f)
    val size = 24.dp

    when (state) {
        HoleState.OPEN -> {
            // Open hole - empty circle
            Box(
                modifier =
                    Modifier
                        .size(size)
                        .border(2.dp, color, RoundedCornerShape(50)),
            )
        }

        HoleState.CLOSED -> {
            // Closed hole - filled circle
            Box(
                modifier =
                    Modifier
                        .size(size)
                        .background(color, RoundedCornerShape(50)),
            )
        }

        HoleState.PARTIALLY_CLOSED -> {
            // Partially closed hole - partially filled circle
            Box(
                modifier = Modifier.size(size),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawArc(
                        color = color,
                        startAngle = 0f,
                        sweepAngle = 180f,
                        useCenter = true,
                        size = Size(size.toPx(), size.toPx()),
                    )
                }
            }
        }
    }
}

/**
 * Song progress bar at the very bottom of the screen
 */
@Composable
fun SongProgressBar(
    currentNoteIndex: Int,
    totalNotes: Int,
) {
    LinearProgressIndicator(
        progress = (currentNoteIndex + 1).toFloat() / totalNotes.toFloat(),
        modifier =
            Modifier
                .fillMaxWidth()
                .height(6.dp),
    )
}

/**
 * Hero mode settings section - now at the top of the screen
 */
@Composable
fun HeroSettingsSection(
    selectedLength: ShakuhachiLength,
    selectedRegister: ShakuhachiRegister,
    onLengthChanged: (ShakuhachiLength) -> Unit,
    onRegisterChanged: (ShakuhachiRegister) -> Unit,
) {
    Surface(
        elevation = 2.dp,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text("Settings", style = MaterialTheme.typography.subtitle2.copy(fontWeight = FontWeight.Bold))

            Spacer(modifier = Modifier.height(8.dp))

            // Shakuhachi length selector
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Length:", modifier = Modifier.width(80.dp))
                Spacer(modifier = Modifier.width(8.dp))

                var expanded by remember { mutableStateOf(false) }

                Box {
                    Button(
                        onClick = { expanded = true },
                        colors =
                            ButtonDefaults.buttonColors(
                                backgroundColor = MaterialTheme.colors.surface,
                                contentColor = MaterialTheme.colors.onSurface,
                            ),
                        border = ButtonDefaults.outlinedBorder,
                    ) {
                        Text(selectedLength.value.toString())
                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                    }

                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                    ) {
                        ShakuhachiPitchDatabase.getAllLengths().forEach { length ->
                            DropdownMenuItem(onClick = {
                                onLengthChanged(length)
                                expanded = false
                            }) {
                                Text(length.value.toString())
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Register selector
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Register:", modifier = Modifier.width(80.dp))
                Spacer(modifier = Modifier.width(8.dp))

                var expanded by remember { mutableStateOf(false) }

                Box {
                    Button(
                        onClick = { expanded = true },
                        colors =
                            ButtonDefaults.buttonColors(
                                backgroundColor = MaterialTheme.colors.surface,
                                contentColor = MaterialTheme.colors.onSurface,
                            ),
                        border = ButtonDefaults.outlinedBorder,
                    ) {
                        Text(selectedRegister.label)
                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                    }

                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                    ) {
                        ShakuhachiPitchDatabase.getAllRegisters().forEach { register ->
                            DropdownMenuItem(onClick = {
                                onRegisterChanged(register)
                                expanded = false
                            }) {
                                Text(register.label)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Create a mock audio capture for testing
 */
@Composable
fun createMockAudioCapture(): AudioCapture {
    return remember {
        object : AudioCapture {
            override val audioSamples = flowOf<AudioCapture.AudioSample>()
            override val captureState = MutableStateFlow(AudioCapture.CaptureState.IDLE).asStateFlow()

            override suspend fun startCapture(
                sampleRate: Int,
                bufferSize: Int,
            ): Boolean = true

            override suspend fun stopCapture() {}

            override suspend fun hasMicrophonePermission(): Boolean = true

            override suspend fun requestMicrophonePermission(): Boolean = true

            override fun release() {}
        }
    }
}

/**
 * Permission dialog for microphone access
 */
@Composable
fun PermissionDialog(
    onRequestPermission: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Microphone Permission Required")
        },
        text = {
            Text("ShakuHero needs access to your microphone to detect pitches while playing songs.")
        },
        confirmButton = {
            Button(onClick = onRequestPermission) {
                Text("Grant Permission")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
