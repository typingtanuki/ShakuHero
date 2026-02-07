package com.shaku.hero.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.createAudioCapture
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.SongNote
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.viewmodel.HeroViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.StrokeCap

/**
 * Hero screen with song selection and playback
 */
@Composable
fun HeroScreen(
    onBack: () -> Unit,
    audioCapture: AudioCapture = createAudioCapture(),
    viewModel: HeroViewModel = remember { HeroViewModel(audioCapture) }
) {
    val uiState by viewModel.uiState.collectAsState()
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header with back button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back")
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                "Hero Mode",
                style = MaterialTheme.typography.h5.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.weight(1f)
            )
            Icon(Icons.Default.MusicNote, contentDescription = "Hero", tint = MaterialTheme.colors.primary)
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // Song selection section
        if (uiState.showSongSelection) {
            SongSelectionSection(
                songs = uiState.availableSongs,
                selectedSong = uiState.selectedSong,
                onSongSelected = { song ->
                    viewModel.selectSong(song)
                },
                onStartPlaying = {
                    viewModel.startPlaying()
                }
            )
        }
        
        // Song playback section
        if (uiState.showSongPlayback) {
            SongPlaybackSection(
                song = uiState.selectedSong,
                currentNote = uiState.currentNote,
                currentNoteIndex = uiState.currentNoteIndex,
                totalNotes = uiState.totalNotes,
                isPlaying = uiState.isPlaying,
                isListening = uiState.isListening,
                lastDetectedPitch = uiState.lastDetectedPitch,
                pitchProximity = uiState.pitchProximity,
                onStopPlaying = {
                    viewModel.stopPlaying()
                },
                onBackToSelection = {
                    viewModel.backToSelection()
                }
            )
        }
        
        // Settings section
        Spacer(modifier = Modifier.height(16.dp))
        
        HeroSettingsSection(
            selectedLength = uiState.selectedLength,
            selectedRegister = uiState.selectedRegister,
            onLengthChanged = { length ->
                viewModel.setLength(length)
            },
            onRegisterChanged = { register ->
                viewModel.setRegister(register)
            }
        )
        
        // Permission dialog
        if (uiState.showPermissionDialog) {
            PermissionDialog(
                onRequestPermission = {
                    viewModel.requestMicrophonePermission()
                },
                onDismiss = {
                    viewModel.dismissPermissionDialog()
                }
            )
        }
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
    onStartPlaying: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            "Select a Song",
            style = MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.Bold)
        )
        
        Spacer(modifier = Modifier.height(8.dp))
        
        // Song list
        LazyColumn(
            modifier = Modifier
                .height(200.dp)
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colors.onSurface.copy(alpha = 0.2f), MaterialTheme.shapes.medium)
        ) {
            items(songs) { song ->
                SongItem(
                    song = song,
                    isSelected = song == selectedSong,
                    onClick = { onSongSelected(song) }
                )
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // Selected song details
        selectedSong?.let { song ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp)
            ) {
                Text(
                    song.title,
                    style = MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.Bold)
                )
                
                Spacer(modifier = Modifier.height(4.dp))
                
                Text(
                    song.description,
                    style = MaterialTheme.typography.body2,
                    color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f)
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                Text(
                    "Difficulty: ${"★".repeat(song.difficulty)}${"☆".repeat(5 - song.difficulty)}",
                    style = MaterialTheme.typography.caption,
                    color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f)
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                Text(
                    "Notation: ${song.notation}",
                    style = MaterialTheme.typography.body2.copy(fontSize = 12.sp),
                    color = MaterialTheme.colors.onSurface.copy(alpha = 0.8f),
                    modifier = Modifier.padding(4.dp)
                )
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // Start playing button
        Button(
            onClick = onStartPlaying,
            enabled = selectedSong != null,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            colors = ButtonDefaults.buttonColors(
                backgroundColor = MaterialTheme.colors.primary,
                contentColor = Color.White,
                disabledBackgroundColor = MaterialTheme.colors.primary.copy(alpha = 0.3f)
            )
        ) {
            Icon(Icons.Default.MusicNote, contentDescription = "Play")
            Spacer(modifier = Modifier.width(8.dp))
            Text("Start Playing")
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
    onClick: () -> Unit
) {
    Surface(
        color = if (isSelected) 
            MaterialTheme.colors.primary.copy(alpha = 0.1f)
            else MaterialTheme.colors.surface,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(8.dp)
        ) {
            Icon(
                if (song.traditional) Icons.Default.Star else Icons.Default.MusicNote,
                contentDescription = if (song.traditional) "Traditional" else "Practice",
                tint = if (song.traditional) MaterialTheme.colors.secondary else MaterialTheme.colors.primary,
                modifier = Modifier.size(20.dp)
            )
            
            Spacer(modifier = Modifier.width(8.dp))
            
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    song.title,
                    style = MaterialTheme.typography.body1
                )
                Text(
                    "Difficulty: ${song.difficulty}/5",
                    style = MaterialTheme.typography.caption,
                    color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f)
                )
            }
            
            Text(
                "★".repeat(song.difficulty),
                style = MaterialTheme.typography.caption,
                color = Color(0xFFFFD700) // Gold color
            )
        }
    }
}

/**
 * Song playback section
 */
@Composable
fun SongPlaybackSection(
    song: ShakuhachiSong?,
    currentNote: SongNote?,
    currentNoteIndex: Int,
    totalNotes: Int,
    isPlaying: Boolean,
    isListening: Boolean,
    lastDetectedPitch: Pair<String, Float>?,
    pitchProximity: Float,
    onStopPlaying: () -> Unit,
    onBackToSelection: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        // Song title and progress
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(onClick = onBackToSelection) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back to selection")
            }
            
            Spacer(modifier = Modifier.width(8.dp))
            
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    song?.title ?: "Playing Song",
                    style = MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.Bold)
                )
                
                if (song != null) {
                    Text(
                        "${currentNoteIndex + 1}/$totalNotes notes",
                        style = MaterialTheme.typography.caption,
                        color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f)
                    )
                }
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // Current note display
        currentNote?.let { note ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Text(
                    "Current Note:",
                    style = MaterialTheme.typography.body2
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                Text(
                    note.note.displayName,
                    style = MaterialTheme.typography.h3.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colors.primary
                )
                
                if (note.isRegisterChange) {
                    Text(
                        "(Register Change)",
                        style = MaterialTheme.typography.body2,
                        color = MaterialTheme.colors.secondary
                    )
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // Progress indicator
                LinearProgressIndicator(
                    progress = (currentNoteIndex + 1).toFloat() / totalNotes.toFloat(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                    color = MaterialTheme.colors.primary
                )
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // Pitch detection feedback
        if (isListening) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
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
                            color = when {
                                pitchProximity > 0.8f -> Color.Green
                                pitchProximity > 0.5f -> Color.Yellow
                                else -> Color.Red
                            },
                            strokeWidth = 6.dp
                        )
                        
                        Spacer(modifier = Modifier.height(4.dp))
                        
                        Text(
                            when {
                                pitchProximity > 0.8f -> "Perfect!"
                                pitchProximity > 0.5f -> "Close"
                                else -> "Try again"
                            },
                            style = MaterialTheme.typography.caption
                        )
                    }
                } ?: run {
                    CircularProgressIndicator(modifier = Modifier.size(32.dp))
                    Text("Detecting pitch...", style = MaterialTheme.typography.caption)
                }
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // Control buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            if (isPlaying) {
                Button(
                    onClick = onStopPlaying,
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = MaterialTheme.colors.secondary,
                        contentColor = Color.White
                    )
                ) {
                    Icon(Icons.Default.MicOff, contentDescription = "Stop")
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Stop Playing")
                }
            }
        }
    }
}

/**
 * Hero mode settings section
 */
@Composable
fun HeroSettingsSection(
    selectedLength: ShakuhachiLength,
    selectedRegister: ShakuhachiRegister,
    onLengthChanged: (ShakuhachiLength) -> Unit,
    onRegisterChanged: (ShakuhachiRegister) -> Unit
) {
    Surface(
        elevation = 2.dp,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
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
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = MaterialTheme.colors.surface,
                            contentColor = MaterialTheme.colors.onSurface
                        ),
                        border = ButtonDefaults.outlinedBorder
                    ) {
                        Text(selectedLength.displayName)
                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                    }
                    
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        ShakuhachiPitchDatabase.getAllLengths().forEach { length ->
                            DropdownMenuItem(onClick = {
                                onLengthChanged(length)
                                expanded = false
                            }) {
                                Text(length.displayName)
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
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = MaterialTheme.colors.surface,
                            contentColor = MaterialTheme.colors.onSurface
                        ),
                        border = ButtonDefaults.outlinedBorder
                    ) {
                        Text(selectedRegister.displayName)
                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                    }
                    
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        ShakuhachiPitchDatabase.getAllRegisters().forEach { register ->
                            DropdownMenuItem(onClick = {
                                onRegisterChanged(register)
                                expanded = false
                            }) {
                                Text(register.displayName)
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
            
            override suspend fun startCapture(sampleRate: Int, bufferSize: Int): Boolean = true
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
    onDismiss: () -> Unit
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
        }
    )
}