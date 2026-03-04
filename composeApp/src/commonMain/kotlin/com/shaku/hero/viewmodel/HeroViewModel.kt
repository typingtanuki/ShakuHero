package com.shaku.hero.viewmodel

import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.PitchDetector
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.audio.createPitchDetector
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitch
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlin.time.TimeSource

/**
 * UI State for Hero Mode
 */
data class HeroUiState(
    val showSongSelection: Boolean = true,
    val showSongPlayback: Boolean = false,
    val availableSongs: List<ShakuhachiSong> = emptyList(),
    val selectedSong: ShakuhachiSong? = null,
    val songNotes: List<ShakuhachiNoteWithRegister> = emptyList(), // All notes in the current song
    val currentNoteIndex: Int = 0, // Index of currently playing note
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
)

/**
 * Difficulty filter settings
 */
data class DifficultyFilters(
    val enableKanFilter: Boolean = true, // Filter out Kan register notes
    val enableDaiKanFilter: Boolean = true, // Filter out Dai Kan register notes
    val enableMeriFilter: Boolean = true, // Filter out Meri (partially closed) notes
    val enableDaiMeriFilter: Boolean = true, // Filter out Dai Meri (double partially closed) notes
)

/**
 * Data class for timing information
 */
data class NoteTiming(
    val currentNoteDuration: Float = 1.0f, // Duration of current note in beats
    val nextNoteDuration: Float = 1.0f, // Duration of next note in beats
    val pauseDuration: Float = 0.5f, // Pause duration between notes in beats
    val elapsedTime: Float = 0.0f, // Time elapsed since current note started
    val totalBeatTime: Float = 4.0f, // Total time for one full cycle (4 beats)
)

class HeroViewModel(
    private val audioCapture: AudioCapture,
    private val tonePlayer: TonePlayer? = null, // Injected for listen mode
) {
    // State for UI
    private val _uiState = MutableStateFlow(HeroUiState())
    val uiState: StateFlow<HeroUiState> = _uiState.asStateFlow()

    // Default BPM for playback (now in UI state)

    // Audio processing
    private val pitchDetector: PitchDetector = createPitchDetector()
    private var audioProcessingJob: Job? = null
    private val processingScope = CoroutineScope(Dispatchers.Default)

    // Song playback state
    private var currentSongNotes: List<ShakuhachiNoteWithRegister> = emptyList()
    private var currentNoteIndex: Int = 0

    // Timing state
    private var timingState: NoteTiming = NoteTiming()
    private var lastUpdateTime: Long = 0
    private val timeSource = TimeSource.Monotonic

    // Difficulty filters
    private var difficultyFilters: DifficultyFilters = DifficultyFilters()

    init {
        // Set up audio capture state monitoring
        setupAudioCaptureMonitoring()

        // Load available songs (asynchronously)
        processingScope.launch {
            loadSongs()
        }
    }

    fun setBpm(newBpm: Int) {
        _uiState.value = _uiState.value.copy(bpm = newBpm)
    }

    /**
     * Load available songs
     */
    private suspend fun loadSongs() {
        val songs = ShakuhachiSongDatabase.getAllSongs()
        _uiState.value =
            _uiState.value.copy(
                availableSongs = songs,
            )
    }

    /**
     * Select a song and prepare for playback (but don't start automatically)
     */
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
                )
            currentSongNotes = song.notes
            currentNoteIndex = 0
        }
    }

    /**
     * Start playing the selected song after it's been selected
     */
    fun startPlaying() {
        processingScope.launch {
            val song = _uiState.value.selectedSong ?: return@launch

// Check microphone permission if microphone is enabled
            if (_uiState.value.isMicrophoneEnabled) {
                val hasPermission = audioCapture.hasMicrophonePermission()
                if (!hasPermission) {
                    _uiState.value =
                        _uiState.value.copy(
                            showPermissionDialog = true,
                        )
                    return@launch
                }
            }

// Start audio capture if microphone is enabled
            var success = true
            if (_uiState.value.isMicrophoneEnabled) {
                success = audioCapture.startCapture(sampleRate = 44100, bufferSize = 1024)
            }

            if (success) {
                _uiState.value =
                    _uiState.value.copy(
                        isPlaying = true,
                        isListening = _uiState.value.isMicrophoneEnabled,
                        showSongSelection = false,
                        showSongPlayback = true,
                        currentNoteIndex = 0,
                        totalNotes = currentSongNotes.size,
                        songNotes = currentSongNotes,
                    )

// Start processing audio samples if microphone is enabled
                if (_uiState.value.isMicrophoneEnabled) {
                    startAudioProcessing()
                }
            } else {
                _uiState.value =
                    _uiState.value.copy(
                        statusMessage = "Failed to start audio capture",
                    )
            }
        }
    }

    /**
     * Play the selected song by machine, respecting note and blank durations.
     * For MIDI songs, uses note durations; for notation, uses 1s per note and 0.5s per blank.
     */
    fun playSongByMachine() {
        processingScope.launch {
            val song = _uiState.value.selectedSong ?: return@launch

// Use song notes directly
            val notes = song.notes

// Get the selected shakuhachi length (default to 1.8 if not set)
            val length = _uiState.value.selectedLength

// Calculate ms per 16th note based on BPM from UI state
// ms per quarter note = 60000 / bpm, so ms per 16th = ms per quarter / 4
            val msPer16th = 60000.0 / _uiState.value.bpm / 4.0

            for ((i, noteWithRegister) in notes.withIndex()) {
                _uiState.value =
                    _uiState.value.copy(
                        currentNoteIndex = i,
                        isPlaying = true,
                        isListening = false,
                        showSongSelection = false,
                        showSongPlayback = true,
                        songNotes = notes,
                        totalNotes = notes.size,
                    )

// Find the pitch for this note and register
                val pitch =
                    try {
                        ShakuhachiPitchDatabase.getPitches(length, noteWithRegister.register)
                            ?.find { it.note == noteWithRegister.note }
                    } catch (e: Exception) {
                        null
                    }

// Play the tone if possible
                val noteDurationMs = (msPer16th * noteWithRegister.noteDuration).toLong().coerceAtLeast(1L)
                if (pitch != null && tonePlayer != null) {
                    tonePlayer.playTone(pitch.frequency, noteDurationMs)
                    delay(noteDurationMs)
                    tonePlayer.stopTone()
                } else {
                    delay(noteDurationMs)
                }

// Pause after note for pauseDuration, unless it's the last note
                if (noteWithRegister.pauseDuration > 0) {
                    val pauseDurationMs = (msPer16th * noteWithRegister.pauseDuration).toLong()
                    delay(pauseDurationMs)
                }
// Stop the tone after the note duration
                tonePlayer?.stopTone()
            }

// Song finished
            _uiState.value =
                _uiState.value.copy(
                    isPlaying = false,
                    isListening = false,
                    statusMessage = "Machine playback finished!",
                )
        }
    }

    /**
     * Helper to determine if a song is a MIDI song.
     * Here, we use a simple heuristic: MIDI songs have an id starting with "midi" or are not in sampleSongs.
     */

    /**
     * Helper to get MIDI note durations for a song.
     * Returns a list of durations in beats, or null if not available.
     */

    /**
     * Stop playing
     */
    fun stopPlaying() {
        processingScope.launch {
            audioProcessingJob?.cancel()
            audioProcessingJob = null

            audioCapture.stopCapture()

            _uiState.value =
                _uiState.value.copy(
                    isPlaying = false,
                    isListening = false,
                    currentNoteIndex = 0,
                    lastDetectedPitch = null,
                    pitchProximity = 0.0f,
                )
        }
    }

    /**
     * Go back to song selection
     */
    fun backToSelection() {
        stopPlaying()
        _uiState.value = _uiState.value.copy(
            showSongSelection = true,
            showSongPlayback = false,
        )
    }

    /**
     * Pause playing (stop listening but keep the playback view)
     */
    fun pausePlaying() {
        processingScope.launch {
            audioProcessingJob?.cancel()
            _uiState.value =
                _uiState.value.copy(
                    isListening = false,
                )
        }
    }

    /**
     * Resume playing after pause
     */
    fun resumePlaying() {
        processingScope.launch {
            if (_uiState.value.isMicrophoneEnabled) {
                startAudioProcessing()
            }
            _uiState.value =
                _uiState.value.copy(
                    isListening = _uiState.value.isMicrophoneEnabled,
                )
        }
    }

    /**
     * Update Kan register filter setting
     */
    fun setKanFilter(enabled: Boolean) {
        difficultyFilters = difficultyFilters.copy(enableKanFilter = enabled)
        processingScope.launch {
            reloadSongsWithFilters()
        }
    }

    /**
     * Update Dai Kan register filter setting
     */
    fun setDaiKanFilter(enabled: Boolean) {
        difficultyFilters = difficultyFilters.copy(enableDaiKanFilter = enabled)
        processingScope.launch {
            reloadSongsWithFilters()
        }
    }

    /**
     * Update Meri filter setting
     */
    fun setMeriFilter(enabled: Boolean) {
        difficultyFilters = difficultyFilters.copy(enableMeriFilter = enabled)
        processingScope.launch {
            reloadSongsWithFilters()
        }
    }

    /**
     * Update Dai Meri filter setting
     */
    fun setDaiMeriFilter(enabled: Boolean) {
        difficultyFilters = difficultyFilters.copy(enableDaiMeriFilter = enabled)
        processingScope.launch {
            reloadSongsWithFilters()
        }
    }

    /**
     * Reload songs based on current filter settings
     */
    private suspend fun reloadSongsWithFilters() {
        val allSongs = ShakuhachiSongDatabase.getAllSongs()
        val filteredSongs = filterSongsByDifficulty(allSongs)
        _uiState.value =
            _uiState.value.copy(
                availableSongs = filteredSongs,
            )
    }

    /**
     * Filter songs based on difficulty settings
     */
    private fun filterSongsByDifficulty(songs: List<ShakuhachiSong>): List<ShakuhachiSong> {
        return songs.filter { song ->
// Check if song contains any notes that should be filtered out
            !shouldFilterSong(song.notes)
        }
    }

    /**
     * Determine if a song should be filtered based on its notes
     */
    private fun shouldFilterSong(notes: List<ShakuhachiNoteWithRegister>): Boolean {
        for (note in notes) {
            if (shouldFilterNote(note.note)) {
                return true
            }
        }
        return false
    }

    /**
     * Determine if a specific note should be filtered based on current settings
     */
    private fun shouldFilterNote(shakuhachiNote: ShakuhachiNote): Boolean {
// Check Kan register notes (thumb hole open)
        if (!difficultyFilters.enableKanFilter &&
            (shakuhachiNote == ShakuhachiNote.HI || shakuhachiNote == ShakuhachiNote.HI_M)
        ) {
            return true
        }

// Check Dai Kan register notes (higher register)
        if (!difficultyFilters.enableDaiKanFilter &&
            (shakuhachiNote == ShakuhachiNote.HI || shakuhachiNote == ShakuhachiNote.HI_M)
        ) {
            return true
        }

// Check Meri notes (partially closed)
        if (!difficultyFilters.enableMeriFilter && isMeriNote(shakuhachiNote)) {
            return true
        }

// Check Dai Meri notes (double partially closed)
        if (!difficultyFilters.enableDaiMeriFilter && isDaiMeriNote(shakuhachiNote)) {
            return true
        }

        return false
    }

    /**
     * Check if a note is a Meri variation (partially closed)
     */
    private fun isMeriNote(note: ShakuhachiNote): Boolean {
        return when (note) {
            ShakuhachiNote.RO_M, ShakuhachiNote.TSU_M, ShakuhachiNote.RE_M,
            ShakuhachiNote.CHI_M, ShakuhachiNote.RI_M, ShakuhachiNote.HI_M,
                -> true

            else -> false
        }
    }

    /**
     * Check if a note is a Dai Meri variation (double partially closed)
     */
    private fun isDaiMeriNote(note: ShakuhachiNote): Boolean {
        return when (note) {
            ShakuhachiNote.TSU_DM, ShakuhachiNote.RI_DM -> true
            else -> false
        }
    }

    /**
     * Set Shakuhachi length
     */
    fun setLength(length: ShakuhachiLength) {
        _uiState.value =
            _uiState.value.copy(
                selectedLength = length,
            )
    }

    /**
     * Request microphone permission
     */
    fun requestMicrophonePermission() {
        processingScope.launch {
            val granted = audioCapture.requestMicrophonePermission()
            _uiState.value =
                _uiState.value.copy(
                    showPermissionDialog = !granted,
                )

            if (granted) {
                startPlaying()
            }
        }
    }

    /**
     * Toggle microphone listening feature
     */
    fun toggleMicrophone() {
        processingScope.launch {
            val newState = !_uiState.value.isMicrophoneEnabled
            _uiState.value =
                _uiState.value.copy(
                    isMicrophoneEnabled = newState,
                )

            // If enabling microphone, start listening if we're playing
            if (newState && _uiState.value.isPlaying) {
                val song = _uiState.value.selectedSong ?: return@launch
                currentSongNotes = song.notes
                currentNoteIndex = 0

                val hasPermission = audioCapture.hasMicrophonePermission()
                if (hasPermission) {
                    val success = audioCapture.startCapture(sampleRate = 44100, bufferSize = 1024)
                    if (success) {
                        _uiState.value =
                            _uiState.value.copy(
                                isListening = true,
                            )
                        startAudioProcessing()
                    }
                } else {
                    _uiState.value =
                        _uiState.value.copy(
                            showPermissionDialog = true,
                        )
                }
            } else if (!newState && _uiState.value.isListening) {
                // If disabling microphone, stop listening
                audioProcessingJob?.cancel()
                audioCapture.stopCapture()
                _uiState.value =
                    _uiState.value.copy(
                        isListening = false,
                    )
            }
        }
    }

    /**
     * Dismiss permission dialog
     */
    fun dismissPermissionDialog() {
        _uiState.value =
            _uiState.value.copy(
                showPermissionDialog = false,
            )
    }

    /**
     * Clean up resources
     */
    fun cleanup() {
        stopPlaying()
        processingScope.cancel()
        audioCapture.release()
    }

    private fun setupAudioCaptureMonitoring() {
        processingScope.launch {
            audioCapture.captureState.collect { state ->
                when (state) {
                    AudioCapture.CaptureState.IDLE -> {
                        if (_uiState.value.isListening) {
                            _uiState.value =
                                _uiState.value.copy(
                                    isListening = false,
                                )
                        }
                    }

                    AudioCapture.CaptureState.STARTING -> {
// Starting state
                    }

                    AudioCapture.CaptureState.CAPTURING -> {
// Capturing state
                    }

                    AudioCapture.CaptureState.STOPPING -> {
// Stopping state
                    }

                    AudioCapture.CaptureState.ERROR -> {
                        _uiState.value =
                            _uiState.value.copy(
                                isListening = false,
                                statusMessage = "Audio capture error",
                                showError = true,
                            )
                    }
                }
            }
        }
    }

    private fun startAudioProcessing() {
        audioProcessingJob =
            audioCapture.audioSamples
                .onEach { sample ->
                    processAudioSample(sample)
                }
                .launchIn(processingScope)
    }

    private fun processAudioSample(sample: AudioCapture.AudioSample) {
// Update timing information
        updateTiming()

// Detect pitch from audio sample
        val pitchResult = pitchDetector.detectPitch(sample.samples, sample.sampleRate)

        if (pitchResult.pitch != null) {
// Find closest Shakuhachi pitch
            val closestPitch =
                ShakuhachiPitchDatabase.findClosestPitch(
                    pitchResult.pitch,
                    _uiState.value.selectedLength,
                    null,
                )

            if (closestPitch != null) {
                val (pitch, proximity) = closestPitch

                _uiState.value =
                    _uiState.value.copy(
                        lastDetectedPitch = Pair(pitch.note.label, pitch.frequency),
                        pitchProximity = proximity,
                    )

// Check if detected pitch matches current target note
                checkNoteMatch(pitch.note)
            }
        }
    }

    /**
     * Update timing information for visual progress indicators
     */
    private fun updateTiming() {
        val currentTime = timeSource.markNow().elapsedNow().inWholeMilliseconds

        if (lastUpdateTime == 0L) {
            lastUpdateTime = currentTime
            return
        }

// Calculate time elapsed since last update (in seconds)
        val deltaTime = (currentTime - lastUpdateTime).toFloat() / 1000.0f
        lastUpdateTime = currentTime

// Update elapsed time for current note
        timingState =
            timingState.copy(
                elapsedTime = timingState.elapsedTime + deltaTime,
            )
    }

    private fun checkNoteMatch(detectedNote: ShakuhachiNote) {
        val currentNote = currentSongNotes.getOrNull(currentNoteIndex) ?: return

// If the detected note matches the current target note
        if (detectedNote == currentNote.note) {
// Move to next note
            currentNoteIndex++

            if (currentNoteIndex < currentSongNotes.size) {
                _uiState.value =
                    _uiState.value.copy(
                        currentNoteIndex = currentNoteIndex,
                    )
            } else {
// Song completed!
                _uiState.value =
                    _uiState.value.copy(
                        currentNoteIndex = currentNoteIndex,
                        statusMessage = "Song completed! Great job!",
                    )

// Stop playing after a short delay
                processingScope.launch {
                    delay(2000)
                    stopPlaying()
                }
            }
        }
    }

    /**
     * Create a mock audio capture for testing
     * In a real app, this would be injected from the platform-specific code
     */
    private fun createMockAudioCapture(): AudioCapture {
        return object : AudioCapture {
            override val audioSamples = flowOf<AudioCapture.AudioSample>()
            override val captureState = MutableStateFlow(AudioCapture.CaptureState.IDLE)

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
