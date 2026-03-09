package com.shaku.hero.viewmodel

import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.PitchDetector
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.audio.createPitchDetector
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.ShakuhachiSongDatabase
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Supported notation styles
 */
enum class NotationStyle {
    KINKO,
    WESTERN,
}

/**
 * UI State for Hero Mode
 */
data class HeroUiState(
    val showSongSelection: Boolean = true,
    val showSongPlayback: Boolean = false,
    val availableSongs: List<ShakuhachiSong> = emptyList(),
    val selectedSong: ShakuhachiSong? = null,
    val songNotes: List<ShakuhachiNoteWithRegister> = emptyList(),
    val currentNoteIndex: Int = 0,
    val totalNotes: Int = 0,
    val isPlaying: Boolean = false,
    val isListening: Boolean = false,
    val lastDetectedPitch: Pair<String, Float>? = null,
    val pitchProximity: Float = 0.0f,
    val selectedLength: ShakuhachiLength = ShakuhachiLength.L_1_8,
    val selectedRegister: ShakuhachiRegister = ShakuhachiRegister.OTSU,
    val statusMessage: String = "Ready to play",
    val showPermissionDialog: Boolean = false,
    val showError: Boolean = false,
    val bpm: Int = 80,
    val isMicrophoneEnabled: Boolean = false,
    val notationStyle: NotationStyle = NotationStyle.KINKO,
    val filters: DifficultyFilters = DifficultyFilters(),
)

/**
 * Difficulty filter settings
 */
data class DifficultyFilters(
    val enableKanFilter: Boolean = true,
    val enableDaiKanFilter: Boolean = true,
    val enableMeriFilter: Boolean = true,
    val enableDaiMeriFilter: Boolean = true,
)

class HeroViewModel(
    private val audioCapture: AudioCapture,
    private val tonePlayer: TonePlayer? = null,
) {
    private val _uiState = MutableStateFlow(HeroUiState())
    val uiState: StateFlow<HeroUiState> = _uiState.asStateFlow()

    private val pitchDetector: PitchDetector = createPitchDetector()
    private var audioProcessingJob: Job? = null
    private val processingScope = CoroutineScope(Dispatchers.Default)

    private var currentNoteIndex: Int = 0
    private var isPaused: Boolean = false
    private var playJob: Job? = null

    init {
        setupAudioCaptureMonitoring()
        processingScope.launch {
            loadSongs()
        }
    }

    fun setBpm(newBpm: Int) {
        _uiState.value = _uiState.value.copy(bpm = newBpm)
    }

    fun setNotationStyle(style: NotationStyle) {
        _uiState.value = _uiState.value.copy(notationStyle = style)
    }

    private suspend fun loadSongs() {
        reloadSongsWithFilters()
    }

    fun selectSong(song: ShakuhachiSong) {
        processingScope.launch {
            _uiState.value =
                _uiState.value.copy(
                    selectedSong = song,
                    showSongSelection = false,
                    showSongPlayback = true,
                    isPlaying = false,
                    songNotes = song.notes,
                    currentNoteIndex = 0,
                    totalNotes = song.notes.size,
                )
            currentNoteIndex = 0
        }
    }

    fun playSongByMachine() {
        if (isPaused) {
            isPaused = false
        } else {
            currentNoteIndex = 0
        }

        playJob?.cancel()
        playJob =
            processingScope.launch {
                val song = _uiState.value.selectedSong ?: return@launch
                val notes = song.notes
                val length = _uiState.value.selectedLength
                val msPer16th = 60000.0 / _uiState.value.bpm / 4.0

                for ((i, noteWithRegister) in notes.withIndex()) {
                    if (i < currentNoteIndex) continue

                    currentNoteIndex = i
                    _uiState.value =
                        _uiState.value.copy(
                            currentNoteIndex = i,
                            isPlaying = true,
                            isListening = false,
                        )

                    val pitch =
                        ShakuhachiPitchDatabase
                            .getPitches(length, noteWithRegister.register)
                            .find { it.note == noteWithRegister.note }

                    val noteDurationMs = (msPer16th * noteWithRegister.noteDuration).toLong().coerceAtLeast(1L)
                    if (pitch != null && tonePlayer != null) {
                        // In Kinko, if there's a pause > 0 before this note (same as previous note), it's not an atari.
                        // The TonePlayer handles atari internally, but we might want to signal it if we had more control.
                        // For now, TonePlayerJvm/Android uses a 300ms 'recent' window.
                        tonePlayer.playTone(pitch.frequency, noteDurationMs, 1.0f)
                        delay(noteDurationMs)
                        tonePlayer.stopTone()
                    } else {
                        delay(noteDurationMs)
                    }

                    if (noteWithRegister.pauseDuration > 0) {
                        val pauseDurationMs = (msPer16th * noteWithRegister.pauseDuration).toLong()
                        delay(pauseDurationMs)
                    }
                    tonePlayer?.stopTone()
                }

                _uiState.value =
                    _uiState.value.copy(
                        isPlaying = false,
                        statusMessage = "Playback finished",
                    )
            }
    }

    fun stopPlaying() {
        processingScope.launch {
            playJob?.cancel()
            playJob = null
            audioProcessingJob?.cancel()
            audioProcessingJob = null
            isPaused = false
            audioCapture.stopCapture()

            _uiState.value =
                _uiState.value.copy(
                    isPlaying = false,
                    isListening = false,
                    currentNoteIndex = 0,
                    lastDetectedPitch = null,
                    pitchProximity = 0.0f,
                )
            currentNoteIndex = 0
        }
    }

    fun backToSelection() {
        stopPlaying()
        _uiState.value =
            _uiState.value.copy(
                showSongSelection = true,
                showSongPlayback = false,
            )
    }

    fun pausePlaying() {
        processingScope.launch {
            playJob?.cancel()
            audioProcessingJob?.cancel()
            isPaused = true
            _uiState.value = _uiState.value.copy(isPlaying = false)
        }
    }

    fun resumePlaying() {
        processingScope.launch {
            if (isPaused) {
                isPaused = false
                _uiState.value = _uiState.value.copy(isPlaying = true)
            }
        }
    }

    fun setKanFilter(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(filters = _uiState.value.filters.copy(enableKanFilter = enabled))
        processingScope.launch { reloadSongsWithFilters() }
    }

    fun setDaiKanFilter(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(filters = _uiState.value.filters.copy(enableDaiKanFilter = enabled))
        processingScope.launch { reloadSongsWithFilters() }
    }

    fun setMeriFilter(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(filters = _uiState.value.filters.copy(enableMeriFilter = enabled))
        processingScope.launch { reloadSongsWithFilters() }
    }

    fun setDaiMeriFilter(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(filters = _uiState.value.filters.copy(enableDaiMeriFilter = enabled))
        processingScope.launch { reloadSongsWithFilters() }
    }

    private suspend fun reloadSongsWithFilters() {
        val allSongs = ShakuhachiSongDatabase.getAllSongs()
        val currentFilters = _uiState.value.filters
        val filteredSongs = allSongs.filter { !shouldFilterSong(it.notes, currentFilters) }
        _uiState.value = _uiState.value.copy(availableSongs = filteredSongs)
    }

    private fun shouldFilterSong(
        notes: List<ShakuhachiNoteWithRegister>,
        filters: DifficultyFilters,
    ): Boolean {
        return notes.any { note ->
            (!filters.enableMeriFilter && note.note.isMeri() && !note.note.isDaiMeri()) ||
                (!filters.enableDaiMeriFilter && note.note.isDaiMeri()) ||
                (!filters.enableKanFilter && note.register == ShakuhachiRegister.KAN) ||
                (!filters.enableDaiKanFilter && note.register == ShakuhachiRegister.DAI_KAN)
        }
    }

    fun setLength(length: ShakuhachiLength) {
        _uiState.value = _uiState.value.copy(selectedLength = length)
    }

    fun toggleMicrophone() {
        processingScope.launch {
            val newState = !_uiState.value.isMicrophoneEnabled
            _uiState.value = _uiState.value.copy(isMicrophoneEnabled = newState)

            if (newState) {
                if (audioCapture.startCapture()) {
                    _uiState.value = _uiState.value.copy(isListening = true)
                    startAudioProcessing()
                }
            } else {
                audioProcessingJob?.cancel()
                audioCapture.stopCapture()
                _uiState.value = _uiState.value.copy(isListening = false)
            }
        }
    }

    fun dismissPermissionDialog() {
        _uiState.value = _uiState.value.copy(showPermissionDialog = false)
    }

    fun cleanup() {
        stopPlaying()
        processingScope.cancel()
        audioCapture.release()
    }

    private fun setupAudioCaptureMonitoring() {
        processingScope.launch {
            audioCapture.captureState.collect { state ->
                when (state) {
                    AudioCapture.CaptureState.IDLE, AudioCapture.CaptureState.STOPPING -> {
                        _uiState.value = _uiState.value.copy(isListening = false)
                    }
                    AudioCapture.CaptureState.CAPTURING, AudioCapture.CaptureState.STARTING -> {
                        _uiState.value = _uiState.value.copy(isListening = true)
                    }
                    AudioCapture.CaptureState.ERROR -> {
                        _uiState.value =
                            _uiState.value.copy(
                                isListening = false,
                                showError = true,
                                statusMessage = "Audio capture error",
                            )
                    }
                }
            }
        }
    }

    private fun startAudioProcessing() {
        audioProcessingJob?.cancel()
        audioProcessingJob =
            processingScope.launch {
                audioCapture.audioSamples.collect { sample ->
                    val result = pitchDetector.detectPitch(sample.samples, sample.sampleRate)
                    val pitch = result.pitch
                    if (pitch != null && result.confidence > 0.5f) {
                        val length = _uiState.value.selectedLength
                        val register = _uiState.value.selectedRegister
                        val closestResult = ShakuhachiPitchDatabase.findClosestPitch(pitch, length, register)

                        if (closestResult != null) {
                            val (closestPitch, proximity) = closestResult
                            _uiState.value =
                                _uiState.value.copy(
                                    lastDetectedPitch = closestPitch.note.label to pitch,
                                    pitchProximity = proximity,
                                )
                        }
                    }
                }
            }
    }
}
