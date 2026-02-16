package com.shaku.hero.viewmodel

import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.PitchDetector
import com.shaku.hero.audio.createPitchDetector
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiPitch
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * ViewModel for the Tuner feature
 */
class TunerViewModel(private val audioCapture: AudioCapture) {
    // State for UI
    private val _uiState = MutableStateFlow(TunerUiState())
    val uiState: StateFlow<TunerUiState> = _uiState.asStateFlow()

    // Audio processing
    private val pitchDetector: PitchDetector = createPitchDetector()
    private var audioProcessingJob: Job? = null
    private val processingScope = CoroutineScope(Dispatchers.Default)

    init {
        // Set up audio capture state monitoring
        setupAudioCaptureMonitoring()
    }

    /**
     * Set Shakuhachi length
     */
    fun setLength(length: ShakuhachiLength) {
        processingScope.launch {
            _uiState.value =
                _uiState.value.copy(
                    selectedLength = length,
                )
            updateAvailablePitches()
        }
    }

    /**
     * Set Shakuhachi register
     */
    fun setRegister(register: ShakuhachiRegister) {
        processingScope.launch {
            _uiState.value =
                _uiState.value.copy(
                    selectedRegister = register,
                )
            updateAvailablePitches()
        }
    }

    /**
     * Start tuning
     */
    fun startTuning() {
        processingScope.launch {
            if (_uiState.value.isListening) return@launch

            // Check microphone permission
            val hasPermission = audioCapture.hasMicrophonePermission()
            if (!hasPermission) {
                _uiState.value =
                    _uiState.value.copy(
                        showPermissionDialog = true,
                    )
                return@launch
            }

            // Start audio capture
            val success = audioCapture.startCapture(sampleRate = 44100, bufferSize = 1024)
            if (success) {
                _uiState.value =
                    _uiState.value.copy(
                        isListening = true,
                        statusMessage = "Listening...",
                    )

                // Start processing audio samples
                startAudioProcessing()
            } else {
                _uiState.value =
                    _uiState.value.copy(
                        statusMessage = "Failed to start audio capture",
                    )
            }
        }
    }

    /**
     * Stop tuning
     */
    fun stopTuning() {
        processingScope.launch {
            audioProcessingJob?.cancel()
            audioProcessingJob = null

            audioCapture.stopCapture()

            _uiState.value =
                _uiState.value.copy(
                    isListening = false,
                    detectedPitch = null,
                    targetPitch = null,
                    pitchProximity = 0.0f,
                    statusMessage = "Ready to tune",
                    upperNote = null,
                    currentNote = null,
                    lowerNote = null,
                )
        }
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
                    targetPitch =
                        _uiState.value.availablePitches.firstOrNull()?.let {
                            Pitch(it.note.shortName, it.frequency)
                        },
                )

            if (granted) {
                startTuning()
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
        stopTuning()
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
                                    statusMessage = "Audio capture stopped",
                                )
                        }
                    }

                    AudioCapture.CaptureState.STARTING -> {
                        _uiState.value =
                            _uiState.value.copy(
                                statusMessage = "Starting audio capture...",
                            )
                    }

                    AudioCapture.CaptureState.CAPTURING -> {
                        _uiState.value =
                            _uiState.value.copy(
                                statusMessage = "Capturing audio",
                            )
                    }

                    AudioCapture.CaptureState.STOPPING -> {
                        _uiState.value =
                            _uiState.value.copy(
                                statusMessage = "Stopping audio capture...",
                            )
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
        // Detect pitch from audio sample
        val pitchResult = pitchDetector.detectPitch(sample.samples, sample.sampleRate)
        val rawPitch = pitchResult.pitch

        if (rawPitch != null) {
            // Find closest Shakuhachi pitch
            val closestPitch =
                ShakuhachiPitchDatabase.findClosestPitch(
                    rawPitch,
                    _uiState.value.selectedLength,
                    _uiState.value.selectedRegister,
                )

            if (closestPitch != null) {
                val (pitch, proximity) = closestPitch

                // Find surrounding notes
                val surroundingPitches =
                    ShakuhachiPitchDatabase.findSurroundingPitches(
                        rawPitch,
                        _uiState.value.selectedLength,
                        _uiState.value.selectedRegister,
                    )

                val upperNote = surroundingPitches?.first?.let { Pitch(it.note.shortName, it.frequency) }
                val currentNote = surroundingPitches?.second?.let { Pitch(it.note.shortName, it.frequency) }
                val lowerNote = surroundingPitches?.third?.let { Pitch(it.note.shortName, it.frequency) }

                _uiState.value =
                    _uiState.value.copy(
                        detectedPitch = Pitch(pitch.note.shortName, pitch.frequency),
                        targetPitch = Pitch(pitch.note.shortName, pitch.frequency),
                        pitchProximity = proximity,
                        statusMessage = "Detected: ${pitch.note.shortName} (${pitch.frequency.toInt()} Hz)",
                        upperNote = upperNote,
                        currentNote = currentNote,
                        lowerNote = lowerNote,
                    )
            } else {
                _uiState.value =
                    _uiState.value.copy(
                        detectedPitch = Pitch("Unknown", pitchResult.pitch),
                        targetPitch = null,
                        pitchProximity = 0.0f,
                        statusMessage = "Detected: ${pitchResult.pitch.toInt()} Hz (Unknown note)",
                        upperNote = null,
                        currentNote = null,
                        lowerNote = null,
                    )
            }
        } else {
            _uiState.value =
                _uiState.value.copy(
                    detectedPitch = null,
                    targetPitch = null,
                    pitchProximity = 0.0f,
                    statusMessage = "No pitch detected",
                    upperNote = null,
                    currentNote = null,
                    lowerNote = null,
                )
        }
    }

    private fun updateAvailablePitches() {
        val pitches =
            ShakuhachiPitchDatabase.getPitches(
                _uiState.value.selectedLength,
                _uiState.value.selectedRegister,
            ) ?: emptyList()
        _uiState.value =
            _uiState.value.copy(
                availablePitches = pitches,
            )
    }
}

data class Pitch(
    val name: String,
    val frequency: Float,
)

/**
 * UI State for Tuner
 */
data class TunerUiState(
    val isListening: Boolean = false,
    val detectedPitch: Pitch? = null,
    val targetPitch: Pitch? = null,
    val pitchProximity: Float = 0.0f,
    val availablePitches: List<ShakuhachiPitch> = emptyList(),
    val selectedLength: ShakuhachiLength = ShakuhachiLength.L_1_8,
    val selectedRegister: ShakuhachiRegister = ShakuhachiRegister.OTSU,
    val statusMessage: String = "Ready to tune",
    val showPermissionDialog: Boolean = false,
    val showError: Boolean = false,
    val upperNote: Pitch? = null,
    val currentNote: Pitch? = null,
    val lowerNote: Pitch? = null,
)

/**
 * Data class for surrounding notes information
 */
data class SurroundingNotes(
    val upperNote: Pitch? = null,
    val currentNote: Pitch? = null,
    val lowerNote: Pitch? = null,
)
