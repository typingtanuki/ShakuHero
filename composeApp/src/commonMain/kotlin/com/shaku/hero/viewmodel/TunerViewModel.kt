package com.shaku.hero.viewmodel

import androidx.lifecycle.ViewModel
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.PitchDetector
import com.shaku.hero.data.AppPreferences
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiPitch
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.notation.NotationSettings
import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.notation.ShakuhachiNoteNotationConverter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * ViewModel for the Tuner feature
 */
class TunerViewModel(
  private val audioCapture: AudioCapture,
  private val pitchDetector: PitchDetector,
  private val preferences: AppPreferences,
) : ViewModel() {
  // State for UI
  private val _uiState = MutableStateFlow(TunerUiState())
  val uiState: StateFlow<TunerUiState> = _uiState.asStateFlow()

  // Audio processing
  private var audioProcessingJob: Job? = null
  private val processingScope = CoroutineScope(Dispatchers.Default)
  private var lastDebugLogTime: Long = 0L

  init {
    // Set up audio capture state monitoring
    setupAudioCaptureMonitoring()

    processingScope.launch {
      preferences.shakuhachiLength.collectLatest { length ->
        _uiState.value = _uiState.value.copy(selectedLength = length)
        updateAvailablePitches()
      }
    }

    processingScope.launch {
      preferences.shakuhachiRegister.collectLatest { register ->
        _uiState.value = _uiState.value.copy(selectedRegister = register)
        updateAvailablePitches()
      }
    }

    processingScope.launch {
      preferences.notation.collectLatest { notation ->
        _uiState.value = _uiState.value.copy(notationSettings = notation)
      }
    }
  }

  /**
   * Set Shakuhachi length
   */
  fun setLength(length: ShakuhachiLength) {
    processingScope.launch {
      preferences.setShakuhachiLength(length)
    }
  }

  /**
   * Set Shakuhachi register
   */
  fun setRegister(register: ShakuhachiRegister) {
    processingScope.launch {
      preferences.setShakuhachiRegister(register)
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
      val success = audioCapture.startCapture(sampleRate = 44100, bufferSize = 4096)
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

  fun clearPermissionDialog() {
    _uiState.value = _uiState.value.copy(showPermissionDialog = false)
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
          clarity = 0.0f,
        )
    }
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
        }.launchIn(processingScope)
  }

  private fun processAudioSample(sample: AudioCapture.AudioSample) {
    // Detect pitch from audio sample
    val pitchResult = pitchDetector.detectPitch(sample.samples, sample.sampleRate)
    val rawPitch = pitchResult.pitch
    val rms = calculateRms(sample.samples)
    val now = System.currentTimeMillis()
    if (now - lastDebugLogTime >= 500L) {
      lastDebugLogTime = now
      println(
        "TunerYIN: samples=${sample.samples.size} rate=${sample.sampleRate} rms=$rms pitch=${rawPitch ?: "null"} confidence=${pitchResult.confidence}",
      )
    }

    if (rawPitch != null) {
      // Find closest Shakuhachi pitch
      val closestResult =
        ShakuhachiPitchDatabase.findClosestPitch(
          rawPitch,
          _uiState.value.selectedLength,
          _uiState.value.selectedRegister,
        )

      if (closestResult != null) {
        // Find surrounding notes
        val surroundingPitches =
          ShakuhachiPitchDatabase.findSurroundingPitches(
            rawPitch,
            _uiState.value.selectedLength,
            _uiState.value.selectedRegister,
          )

        val glyphSet = _uiState.value.notationSettings?.noteGlyphSet ?: NoteGlyphSet.KINKO_KANA

        val upperNote =
          surroundingPitches?.upper?.let {
            Pitch(
              ShakuhachiNoteNotationConverter.getLabel(it.note, glyphSet),
              it.frequency,
            )
          }
        val currentNote =
          surroundingPitches?.current?.let {
            Pitch(
              ShakuhachiNoteNotationConverter.getLabel(it.note, glyphSet),
              it.frequency,
            )
          }
        val lowerNote =
          surroundingPitches?.lower?.let {
            Pitch(
              ShakuhachiNoteNotationConverter.getLabel(it.note, glyphSet),
              it.frequency,
            )
          }

        _uiState.value =
          _uiState.value.copy(
            detectedPitch =
              Pitch(
                ShakuhachiNoteNotationConverter.getLabel(closestResult.pitch.note, glyphSet),
                closestResult.pitch.frequency,
              ),
            targetPitch =
              Pitch(
                ShakuhachiNoteNotationConverter.getLabel(closestResult.pitch.note, glyphSet),
                closestResult.pitch.frequency,
              ),
            pitchProximity = closestResult.proximity,
            statusMessage =
              "Detected: " +
                "${ShakuhachiNoteNotationConverter.getLabel(closestResult.pitch.note, glyphSet)} " +
                "(${closestResult.pitch.frequency.toInt()} Hz)",
            upperNote = upperNote,
            currentNote = currentNote,
            lowerNote = lowerNote,
            clarity = pitchResult.confidence,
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
            clarity = pitchResult.confidence,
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
          clarity = 0.0f,
        )
    }
  }

  private fun updateAvailablePitches() {
    val pitches =
      ShakuhachiPitchDatabase.getPitches(
        _uiState.value.selectedLength,
        _uiState.value.selectedRegister,
      )
    _uiState.value =
      _uiState.value.copy(
        availablePitches = pitches,
      )
  }

  private fun calculateRms(samples: FloatArray): Float {
    if (samples.isEmpty()) return 0f
    var sum = 0f
    for (s in samples) sum += s * s
    return kotlin.math.sqrt(sum / samples.size)
  }

  override fun onCleared() {
    super.onCleared()
    cleanup()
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
  val notationSettings: NotationSettings? = null,
  val clarity: Float = 0.0f,
)
