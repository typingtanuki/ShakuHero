package com.shaku.hero.ui.components

import com.shaku.hero.audio.SongToneStyle
import com.shaku.hero.data.CustomPitchRange
import com.shaku.hero.data.PrintedScoreDraft
import com.shaku.hero.data.SavedSongLoadIssue
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.notation.NotationSettings
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import com.shaku.hero.viewmodel.DifficultyFilters
import com.shaku.hero.viewmodel.SongSelectionTab

/**
 * Interface for components that need song selection state
 */
interface SongSelectionUiState {
  val customPitchRange: CustomPitchRange?
  val useCustomRange: Boolean
  val selectedTab: SongSelectionTab
  val availableSongs: List<ShakuhachiSong>
  val savedSongs: List<ShakuhachiSong>
  val savedSongLoadIssues: List<SavedSongLoadIssue>
  val midiLoadProgress: Triple<String, Int, Int>?
  val selectedSong: ShakuhachiSong?
  val filters: DifficultyFilters
  val searchQuery: String
  val songStringInput: String
  val importedMidiTracks: List<ShakuhachiSong>
  val isRecognizingScore: Boolean
  val errorTitle: String?
  val errorMessage: String?
}

/**
 * Interface for components that need song playback state
 */
interface SongPlaybackUiState {
  val selectedSong: ShakuhachiSong?
  val errorTitle: String?
  val errorMessage: String?
  val songNotes: List<ShakuhachiNoteWithRegister>
  val currentNoteIndex: Int
  val playbackNoteIndex: Int
  val playbackProgress: Float
  val isPlaybackInPause: Boolean
  val playAlongNoteIndex: Int
  val playAlongProgress: Float
  val isPlayAlongInPause: Boolean
  val isPlaying: Boolean
  val loopStartIndex: Int?
  val loopEndIndex: Int?
  val isListening: Boolean
  val isMicrophoneEnabled: Boolean
  val isDynamic: Boolean
  val notation: NotationSettings
  val lastDetectedPitch: Pair<String, Float>?
  val pitchProximity: Float
  val noteCorrectDurationProgress: Map<Int, Float>
  val selectedLength: ShakuhachiLength
  val totalNotes: Int
  val countdownSeconds: Int
  val leadInUnits: Int
  val showSilentBeatMarkers: Boolean
  val scoreReviewDraft: PrintedScoreDraft?
  val isAligningAudio: Boolean
  val canTogglePerformanceTakeControls: Boolean get() = false
  val showPerformanceTakeControls: Boolean get() = false
  val hasPerformanceTake: Boolean get() = false
  val isRecordingTake: Boolean get() = false
  val isSavingPerformanceTake: Boolean get() = false
  val isPlayingTake: Boolean get() = false
  val performanceTakeDurationMs: Long get() = 0L
  val performanceTakeMix: Float get() = 0.5f
}

/**
 * Interface for components that need song settings state
 */
interface HeroSettingsUiState {
  val songToneStyle: SongToneStyle
  val selectedLength: ShakuhachiLength
  val customPitchRange: CustomPitchRange?
  val useCustomRange: Boolean
  val bpm: Int
  val notation: NotationSettings
  val selectedSong: ShakuhachiSong?
  val showSilentBeatMarkers: Boolean
}
