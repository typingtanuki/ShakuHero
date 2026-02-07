package com.shaku.hero.viewmodel

import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.PitchDetector
import com.shaku.hero.audio.createPitchDetector
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiPitch
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.ShakuhachiSongDatabase
import com.shaku.hero.data.SongNote
import com.shaku.hero.data.SongNotationParser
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

/**
 * ViewModel for the Hero mode
 */
class HeroViewModel(private val audioCapture: AudioCapture) {
    
    // State for UI
    private val _uiState = MutableStateFlow(HeroUiState())
    val uiState: StateFlow<HeroUiState> = _uiState.asStateFlow()
    
    // Audio processing
    private val pitchDetector: PitchDetector = createPitchDetector()
    private var audioProcessingJob: Job? = null
    private val processingScope = CoroutineScope(Dispatchers.Default)
    
    // Song playback state
    private var currentSongNotes: List<SongNote> = emptyList()
    private var currentNoteIndex: Int = 0
    private var targetPitch: ShakuhachiPitch? = null
    
    init {
        // Load available songs
        loadSongs()
        
        // Set up audio capture state monitoring
        setupAudioCaptureMonitoring()
    }
    
    /**
     * Load available songs
     */
    private fun loadSongs() {
        val songs = ShakuhachiSongDatabase.getAllSongs()
        _uiState.value = _uiState.value.copy(
            availableSongs = songs
        )
    }
    
    /**
     * Select a song
     */
    fun selectSong(song: ShakuhachiSong) {
        _uiState.value = _uiState.value.copy(
            selectedSong = song
        )
    }
    
    /**
     * Start playing the selected song
     */
    fun startPlaying() {
        processingScope.launch {
            val song = _uiState.value.selectedSong ?: return@launch
            
            // Check microphone permission
            val hasPermission = audioCapture.hasMicrophonePermission()
            if (!hasPermission) {
                _uiState.value = _uiState.value.copy(
                    showPermissionDialog = true
                )
                return@launch
            }
            
            // Parse song notation
            currentSongNotes = SongNotationParser.parseNotation(song.notation)
            currentNoteIndex = 0
            
            // Start audio capture
            val success = audioCapture.startCapture(sampleRate = 44100, bufferSize = 1024)
            if (success) {
                _uiState.value = _uiState.value.copy(
                    isPlaying = true,
                    isListening = true,
                    showSongSelection = false,
                    showSongPlayback = true,
                    currentNoteIndex = 0,
                    totalNotes = currentSongNotes.size,
                    currentNote = currentSongNotes.firstOrNull()
                )
                
                // Start processing audio samples
                startAudioProcessing()
            } else {
                _uiState.value = _uiState.value.copy(
                    statusMessage = "Failed to start audio capture"
                )
            }
        }
    }
    
    /**
     * Stop playing
     */
    fun stopPlaying() {
        processingScope.launch {
            audioProcessingJob?.cancel()
            audioProcessingJob = null
            
            audioCapture.stopCapture()
            
            _uiState.value = _uiState.value.copy(
                isPlaying = false,
                isListening = false,
                showSongSelection = true,
                showSongPlayback = false,
                lastDetectedPitch = null,
                pitchProximity = 0.0f
            )
        }
    }
    
    /**
     * Go back to song selection
     */
    fun backToSelection() {
        stopPlaying()
    }
    
    /**
     * Set Shakuhachi length
     */
    fun setLength(length: ShakuhachiLength) {
        _uiState.value = _uiState.value.copy(
            selectedLength = length
        )
        updateTargetPitch()
    }
    
    /**
     * Set Shakuhachi register
     */
    fun setRegister(register: ShakuhachiRegister) {
        _uiState.value = _uiState.value.copy(
            selectedRegister = register
        )
        updateTargetPitch()
    }
    
    /**
     * Request microphone permission
     */
    fun requestMicrophonePermission() {
        processingScope.launch {
            val granted = audioCapture.requestMicrophonePermission()
            _uiState.value = _uiState.value.copy(
                showPermissionDialog = !granted
            )
            
            if (granted) {
                startPlaying()
            }
        }
    }
    
    /**
     * Dismiss permission dialog
     */
    fun dismissPermissionDialog() {
        _uiState.value = _uiState.value.copy(
            showPermissionDialog = false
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
                            _uiState.value = _uiState.value.copy(
                                isListening = false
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
                        _uiState.value = _uiState.value.copy(
                            isListening = false,
                            statusMessage = "Audio capture error",
                            showError = true
                        )
                    }
                }
            }
        }
    }
    
    private fun startAudioProcessing() {
        audioProcessingJob = audioCapture.audioSamples
            .onEach { sample ->
                processAudioSample(sample)
            }
            .launchIn(processingScope)
    }
    
    private fun processAudioSample(sample: AudioCapture.AudioSample) {
        // Detect pitch from audio sample
        val pitchResult = pitchDetector.detectPitch(sample.samples, sample.sampleRate)
        
        if (pitchResult.pitch != null) {
            // Find closest Shakuhachi pitch
            val closestPitch = ShakuhachiPitchDatabase.findClosestPitch(
                pitchResult.pitch,
                _uiState.value.selectedLength,
                _uiState.value.selectedRegister
            )
            
            if (closestPitch != null) {
                val (pitch, proximity) = closestPitch
                
                _uiState.value = _uiState.value.copy(
                    lastDetectedPitch = Pair(pitch.note.shortName, pitch.frequency),
                    pitchProximity = proximity
                )
                
                // Check if detected pitch matches current target note
                checkNoteMatch(pitch.note)
            }
        }
    }
    
    private fun checkNoteMatch(detectedNote: ShakuhachiNote) {
        val currentNote = currentSongNotes.getOrNull(currentNoteIndex) ?: return
        
        // If the detected note matches the current target note
        if (detectedNote == currentNote.note) {
            // Move to next note
            currentNoteIndex++
            
            if (currentNoteIndex < currentSongNotes.size) {
                _uiState.value = _uiState.value.copy(
                    currentNoteIndex = currentNoteIndex,
                    currentNote = currentSongNotes[currentNoteIndex]
                )
            } else {
                // Song completed!
                _uiState.value = _uiState.value.copy(
                    currentNoteIndex = currentNoteIndex,
                    currentNote = null,
                    statusMessage = "Song completed! Great job!"
                )
                
                // Stop playing after a short delay
                processingScope.launch {
                    delay(2000)
                    stopPlaying()
                }
            }
        }
    }
    
    private fun updateTargetPitch() {
        val currentNote = currentSongNotes.getOrNull(currentNoteIndex) ?: return
        
        // Get the target pitch for the current note
        val pitches = ShakuhachiPitchDatabase.getPitches(
            _uiState.value.selectedLength,
            _uiState.value.selectedRegister
        ) ?: return
        
        // Find the pitch that matches the current note
        targetPitch = pitches.find { it.note == currentNote.note }
    }
    
    /**
     * Create a mock audio capture for testing
     * In a real app, this would be injected from the platform-specific code
     */
    private fun createMockAudioCapture(): AudioCapture {
        return object : AudioCapture {
            override val audioSamples = flowOf<AudioCapture.AudioSample>()
            override val captureState = MutableStateFlow(AudioCapture.CaptureState.IDLE)
            
            override suspend fun startCapture(sampleRate: Int, bufferSize: Int): Boolean = true
            override suspend fun stopCapture() {}
            override suspend fun hasMicrophonePermission(): Boolean = true
            override suspend fun requestMicrophonePermission(): Boolean = true
            override fun release() {}
        }
    }
}

/**
 * UI State for Hero Mode
 */
data class HeroUiState(
    val showSongSelection: Boolean = true,
    val showSongPlayback: Boolean = false,
    val availableSongs: List<ShakuhachiSong> = emptyList(),
    val selectedSong: ShakuhachiSong? = null,
    val currentNote: SongNote? = null,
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
    val showError: Boolean = false
)