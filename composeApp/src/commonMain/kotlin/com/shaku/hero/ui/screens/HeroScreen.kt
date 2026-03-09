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

    DisposableEffect(Unit) {
        onDispose {
            viewModel.cleanup()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        // TOP ROW: User Settings
        // Compact and without notation selector during song selection
        heroSettingsSection(
            selectedLength = uiState.selectedLength,
            bpm = uiState.bpm,
            notationStyle = uiState.notationStyle,
            showNotationSelector = !uiState.showSongSelection,
            isCompact = !uiState.showSongSelection,
            onLengthChanged = { length ->
                viewModel.setLength(length)
            },
            onBpmChanged = { bpm ->
                viewModel.setBpm(bpm)
            },
            onNotationStyleChanged = { style ->
                viewModel.setNotationStyle(style)
            },
        )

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
                        filters = uiState.filters,
                        onFiltersChanged = { filters ->
                            viewModel.setMeriFilter(filters.enableMeriFilter)
                            viewModel.setDaiMeriFilter(filters.enableDaiMeriFilter)
                            viewModel.setKanFilter(filters.enableKanFilter)
                            viewModel.setDaiKanFilter(filters.enableDaiKanFilter)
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
                        notationStyle = uiState.notationStyle,
                        selectedLength = uiState.selectedLength,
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

        if (uiState.showSongPlayback && uiState.selectedSong != null) {
            songProgressBar(
                currentNoteIndex = uiState.currentNoteIndex,
                totalNotes = uiState.totalNotes,
            )
        }
    }
}
