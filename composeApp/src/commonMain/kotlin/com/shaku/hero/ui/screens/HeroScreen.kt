package com.shaku.hero.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.TonePlayerFactory
import com.shaku.hero.ui.components.heroSettingsSection
import com.shaku.hero.ui.components.songPlaybackSection
import com.shaku.hero.ui.components.songProgressBar
import com.shaku.hero.ui.components.songSelectionSection
import com.shaku.hero.viewmodel.HeroViewModel

/**
 * Hero screen with song selection and playback
 */
@Composable
fun heroScreen(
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
        heroSettingsSection(
            selectedLength = uiState.selectedLength,
            bpm = uiState.bpm,
            onLengthChanged = { length ->
                viewModel.setLength(length)
            },
            onRegisterChanged = { },
            onBpmChanged = { bpm ->
                viewModel.setBpm(bpm)
            },
        )

        // BOTTOM ROW: The Song (horizontal note list)
        androidx.compose.foundation.layout.Box(
            modifier = Modifier.weight(1f),
        ) {
            when {
                uiState.showSongSelection -> {
                    songSelectionSection(
                        songs = uiState.availableSongs,
                        selectedSong = uiState.selectedSong,
                        onSongSelected = { song ->
                            viewModel.selectSong(song)
                        },
                    )
                }

                uiState.showSongPlayback && uiState.selectedSong != null -> {
                    songPlaybackSection(
                        songNotes = uiState.songNotes,
                        currentNoteIndex = uiState.currentNoteIndex,
                        isListening = uiState.isListening,
                        isPlaying = uiState.isPlaying,
                        lastDetectedPitch = uiState.lastDetectedPitch,
                        pitchProximity = uiState.pitchProximity,
                        isMicrophoneEnabled = uiState.isMicrophoneEnabled,
                        onBackToSelection = {
                            viewModel.backToSelection()
                        },
                        onPlayPause = {
                            if (uiState.isPlaying) {
                                viewModel.pausePlaying()
                            } else {
                                viewModel.playSongByMachine()
                            }
                        },
                        onStop = {
                            viewModel.stopPlaying()
                        },
                        onToggleMicrophone = {
                            viewModel.toggleMicrophone()
                        },
                    )
                }
            }
        }

        // Progress bar at the very bottom
        if (uiState.showSongPlayback && uiState.selectedSong != null) {
            songProgressBar(
                currentNoteIndex = uiState.currentNoteIndex,
                totalNotes = uiState.totalNotes,
            )
        }
    }
}
