package com.shaku.hero.viewmodel

import androidx.lifecycle.ViewModel
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.MonotonicTime
import com.shaku.hero.audio.PitchDetector
import com.shaku.hero.data.AppPreferences
import com.shaku.hero.data.CustomPitchRange
import com.shaku.hero.data.InstrumentPitchCalibration
import com.shaku.hero.data.InstrumentPitchCalibrationKey
import com.shaku.hero.data.KskPitchCalibration
import com.shaku.hero.data.KskPitchCalibrationKey
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitch
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.TozanPitchCalibration
import com.shaku.hero.data.TozanPitchCalibrationKey
import com.shaku.hero.data.TozanPitchModifier
import com.shaku.hero.data.notation.NotationPreset
import com.shaku.hero.data.notation.NotationSettings
import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.notation.ShakuhachiNoteNotationConverter
import com.shaku.hero.data.notation.supportsU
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
  private var calibrationStartedAt: Long? = null
  private var calibrationFrequencySum = 0f
  private var calibrationSampleCount = 0
  private var useCustomRangePreference = false
  private val calibrationFrequencies = mutableListOf<Float>()
  private var pendingTozanPitchKey: TozanPitchCalibrationKey? = null
  private var pendingKskPitchKey: KskPitchCalibrationKey? = null
  private var pendingInstrumentPitchKey: InstrumentPitchCalibrationKey? = null
  private val tozanCaptureFrequencies = FloatArray(256)
  private var tozanCaptureCount = 0
  private var tozanCaptureStartedAt: Long? = null
  private var tozanCaptureFrequencySum = 0f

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
      preferences.customPitchRange.collectLatest { range ->
        _uiState.value =
          _uiState.value.copy(
            customPitchRange = range,
            useCustomRange = useCustomRangePreference && range != null,
          )
        updateAvailablePitches()
      }
    }

    processingScope.launch {
      preferences.useCustomPitchRange.collectLatest { enabled ->
        useCustomRangePreference = enabled
        _uiState.value = _uiState.value.copy(useCustomRange = enabled && _uiState.value.customPitchRange != null)
        updateAvailablePitches()
      }
    }

    processingScope.launch {
      preferences.notation.collectLatest(::updateNotationSettings)
    }

    processingScope.launch {
      preferences.tozanPitchCalibration.collectLatest { calibration ->
        _uiState.value = _uiState.value.copy(tozanPitchCalibration = calibration)
      }
    }

    processingScope.launch {
      preferences.kskPitchCalibration.collectLatest { calibration ->
        _uiState.value = _uiState.value.copy(kskPitchCalibration = calibration)
      }
    }
    processingScope.launch {
      preferences.instrumentPitchCalibration.collectLatest { calibration ->
        _uiState.value = _uiState.value.copy(instrumentPitchCalibration = calibration)
        updateAvailablePitches()
      }
    }
  }

  fun setNotationPreset(preset: NotationPreset) {
    updateNotationSettings(preset.toSettings())
  }

  private fun updateNotationSettings(notation: NotationSettings) {
    val state = _uiState.value
    val selectedNote =
      if (state.selectedInstrumentPitchNote == ShakuhachiNote.KSK_U && !notation.noteGlyphSet.supportsU()) {
        ShakuhachiNote.RO
      } else {
        state.selectedInstrumentPitchNote
      }
    _uiState.value = state.copy(notationSettings = notation, selectedInstrumentPitchNote = selectedNote)
    updateAvailablePitches()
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
  fun useCustomRange(enabled: Boolean) {
    val shouldEnable = enabled && _uiState.value.customPitchRange != null
    _uiState.value = _uiState.value.copy(useCustomRange = shouldEnable)
    processingScope.launch { preferences.setUseCustomPitchRange(shouldEnable) }
    updateAvailablePitches()
  }

  fun captureTozanPitchTarget(
    baseNote: ShakuhachiNote,
    modifier: TozanPitchModifier,
    register: ShakuhachiRegister,
  ) {
    if (_uiState.value.calibrating || pendingKskPitchKey != null || pendingInstrumentPitchKey != null) {
      _uiState.value = _uiState.value.copy(tozanPitchCaptureMessage = "Finish the custom tuning calibration first")
      return
    }
    pendingTozanPitchKey = TozanPitchCalibrationKey(baseNote, modifier, register)
    resetTozanPitchCapture()
    _uiState.value = _uiState.value.copy(tozanPitchCaptureActive = true, tozanPitchCaptureMessage = "Play the selected note steadily")
    startTuning()
  }

  fun captureKskPitchTarget(
    note: ShakuhachiNote,
    register: ShakuhachiRegister,
  ) {
    if (_uiState.value.calibrating || pendingTozanPitchKey != null || pendingInstrumentPitchKey != null) {
      _uiState.value = _uiState.value.copy(kskPitchCaptureMessage = "Finish the current calibration first")
      return
    }
    require(note == ShakuhachiNote.TSU_M || note == ShakuhachiNote.KSK_U)
    pendingKskPitchKey = KskPitchCalibrationKey(note, register)
    resetTozanPitchCapture()
    _uiState.value = _uiState.value.copy(kskPitchCaptureActive = true, kskPitchCaptureMessage = "Play the selected note steadily")
    startTuning()
  }

  fun cancelKskPitchCapture() {
    if (pendingKskPitchKey == null) return
    pendingKskPitchKey = null
    resetTozanPitchCapture()
    _uiState.value = _uiState.value.copy(kskPitchCaptureActive = false, kskPitchCaptureMessage = "Capture cancelled")
  }

  fun clearKskPitchTarget(key: KskPitchCalibrationKey) {
    val updated = _uiState.value.kskPitchCalibration.withoutEntry(key)
    processingScope.launch { preferences.setKskPitchCalibration(updated) }
  }

  fun cancelTozanPitchCapture() {
    if (pendingTozanPitchKey == null) return
    pendingTozanPitchKey = null
    resetTozanPitchCapture()
    _uiState.value = _uiState.value.copy(tozanPitchCaptureActive = false, tozanPitchCaptureMessage = "Capture cancelled")
  }

  fun clearTozanPitchTarget(key: TozanPitchCalibrationKey) {
    val updated = _uiState.value.tozanPitchCalibration.withoutEntry(key)
    processingScope.launch {
      preferences.setTozanPitchCalibration(updated)
    }
  }

  fun setInstrumentPitchNote(note: ShakuhachiNote) {
    val state = _uiState.value
    val key = InstrumentPitchCalibrationKey(note, state.selectedLength, state.selectedRegister)
    if (!key.isSupported() || (note == ShakuhachiNote.KSK_U && state.notationSettings?.noteGlyphSet?.supportsU() != true)) return
    _uiState.value = state.copy(selectedInstrumentPitchNote = note)
  }

  fun captureInstrumentPitchTarget() {
    val state = _uiState.value
    if (state.calibrating || pendingTozanPitchKey != null || pendingKskPitchKey != null || pendingInstrumentPitchKey != null) {
      _uiState.value = state.copy(instrumentPitchCaptureMessage = "Finish the current calibration first")
      return
    }
    val key = InstrumentPitchCalibrationKey(state.selectedInstrumentPitchNote, state.selectedLength, state.selectedRegister)
    if (!key.isSupported()) {
      _uiState.value = state.copy(instrumentPitchCaptureMessage = "This note/register combination is not supported")
      return
    }
    pendingInstrumentPitchKey = key
    resetTozanPitchCapture()
    _uiState.value =
      state.copy(
        instrumentPitchCaptureActive = true,
        instrumentPitchCaptureMessage = "Play the selected note steadily",
      )
    startTuning()
  }

  fun cancelInstrumentPitchCapture() {
    if (pendingInstrumentPitchKey == null) return
    pendingInstrumentPitchKey = null
    resetTozanPitchCapture()
    _uiState.value = _uiState.value.copy(instrumentPitchCaptureActive = false, instrumentPitchCaptureMessage = "Capture cancelled")
  }

  fun clearInstrumentPitchTarget(key: InstrumentPitchCalibrationKey) {
    val updated = _uiState.value.instrumentPitchCalibration.withoutEntry(key)
    processingScope.launch { preferences.setInstrumentPitchCalibration(updated) }
  }

  private fun resetTozanPitchCapture() {
    tozanCaptureCount = 0
    tozanCaptureStartedAt = null
    tozanCaptureFrequencySum = 0f
  }

  fun startCalibration() {
    if (pendingTozanPitchKey != null || pendingKskPitchKey != null || pendingInstrumentPitchKey != null) {
      _uiState.value = _uiState.value.copy(statusMessage = "Finish the current calibration first")
      return
    }
    calibrationFrequencies.clear()
    resetCalibrationTone()
    _uiState.value = _uiState.value.copy(calibrating = true, calibrationStep = 0, useCustomRange = false)
    startTuning()
  }

  private fun resetCalibrationTone() {
    calibrationStartedAt = null
    calibrationFrequencySum = 0f
    calibrationSampleCount = 0
  }

  fun setRegister(register: ShakuhachiRegister) {
    val state = _uiState.value
    val key = InstrumentPitchCalibrationKey(state.selectedInstrumentPitchNote, state.selectedLength, register)
    if (!key.isSupported() || (key.note == ShakuhachiNote.KSK_U && state.notationSettings?.noteGlyphSet?.supportsU() != true)) {
    }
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
      pendingTozanPitchKey = null
      pendingKskPitchKey = null
      pendingInstrumentPitchKey = null
      resetTozanPitchCapture()

      _uiState.value =
        _uiState.value.copy(
          isListening = false,
          calibrating = false,
          tozanPitchCaptureActive = false,
          kskPitchCaptureActive = false,
          useCustomRange = useCustomRangePreference && _uiState.value.customPitchRange != null,
          detectedPitch = null,
          targetPitch = null,
          pitchProximity = 0.0f,
          statusMessage = "Ready to tune",
          upperNote = null,
          currentNote = null,
          lowerNote = null,
          clarity = 0.0f,
          instrumentPitchCaptureActive = false,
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
    val state = _uiState.value
    val pitchResult =
      pitchDetector.detectPitch(
        sample.samples,
        sample.sampleRate,
        state.minimumPitchFrequency,
        state.maximumPitchFrequency,
      )
    val rawPitch = pitchResult.pitch
    val rms = calculateRms(sample.samples)
    val now = MonotonicTime.nowMs()
    if (now - lastDebugLogTime >= 500L) {
      lastDebugLogTime = now
      println(
        "TunerYIN: samples=${sample.samples.size} rate=${sample.sampleRate} rms=$rms pitch=${rawPitch ?: "null"} confidence=${pitchResult.confidence}",
      )
    }

    if (_uiState.value.calibrating) {
      val now = MonotonicTime.nowMs()
      if (rawPitch != null && rms > 0.005f && pitchResult.confidence >= 0.8f) {
        val start = calibrationStartedAt
        val average = if (calibrationSampleCount == 0) rawPitch else calibrationFrequencySum / calibrationSampleCount
        if (start == null || kotlin.math.abs(rawPitch - average) / average > 0.02f) {
          resetCalibrationTone()
          calibrationStartedAt = now
        }
        calibrationFrequencySum += rawPitch
        calibrationSampleCount++
        val stableStart = calibrationStartedAt ?: now
        if (now - stableStart >= 2000L && calibrationSampleCount > 1) {
          calibrationFrequencies.add(calibrationFrequencySum / calibrationSampleCount)
          resetCalibrationTone()
          if (calibrationFrequencies.size == 4) {
            val range =
              CustomPitchRange(
                calibrationFrequencies[0],
                calibrationFrequencies[1],
                calibrationFrequencies[2],
                calibrationFrequencies[3],
              )
            if (range.isValid()) {
              processingScope.launch {
                preferences.setCustomPitchRange(range)
                preferences.setUseCustomPitchRange(true)
              }
              _uiState.value =
                _uiState.value.copy(
                  calibrating = false,
                  calibrationStep = 4,
                  useCustomRange = true,
                  statusMessage = "Custom tuning range saved",
                )
              stopTuning()
            } else {
              calibrationFrequencies.clear()
              _uiState.value =
                _uiState.value.copy(
                  calibrating = false,
                  calibrationStep = 0,
                  statusMessage = "Calibration range was invalid. Start calibration again.",
                )
              stopTuning()
            }
          } else {
            _uiState.value = _uiState.value.copy(calibrationStep = calibrationFrequencies.size)
          }
        }
      } else {
        resetCalibrationTone()
      }
      return
    }

    if (pendingTozanPitchKey != null) {
      processTozanPitchCapture(rawPitch, rms, pitchResult.confidence, now)
      return
    }
    if (pendingKskPitchKey != null) {
      processKskPitchCapture(rawPitch, rms, pitchResult.confidence, now)
      return
    }
    if (pendingInstrumentPitchKey != null) {
      processInstrumentPitchCapture(rawPitch, rms, pitchResult.confidence, now)
      return
    }

    if (rawPitch != null) {
      // Find closest Shakuhachi pitch
      val closestResult =
        ShakuhachiPitchDatabase.findClosestPitch(
          rawPitch,
          _uiState.value.selectedLength,
          _uiState.value.selectedRegister,
          _uiState.value.customPitchRange.takeIf { _uiState.value.useCustomRange },
          _uiState.value.notationSettings
            ?.noteGlyphSet
            ?.supportsU() == true,
          _uiState.value.instrumentPitchCalibration,
        )

      if (closestResult != null) {
        // Find surrounding notes
        val surroundingPitches =
          ShakuhachiPitchDatabase.findSurroundingPitches(
            rawPitch,
            _uiState.value.selectedLength,
            _uiState.value.selectedRegister,
            _uiState.value.customPitchRange.takeIf { _uiState.value.useCustomRange },
            _uiState.value.notationSettings
              ?.noteGlyphSet
              ?.supportsU() == true,
            _uiState.value.instrumentPitchCalibration,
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

  private fun processTozanPitchCapture(
    rawPitch: Float?,
    rms: Float,
    confidence: Float,
    now: Long,
  ) {
    val key = pendingTozanPitchKey ?: return
    if (rawPitch == null || rms <= 0.005f || confidence < 0.8f) {
      resetTozanPitchCapture()
      _uiState.value = _uiState.value.copy(tozanPitchCaptureMessage = "Play the selected note steadily")
      return
    }

    val average = if (tozanCaptureCount == 0) rawPitch else tozanCaptureFrequencySum / tozanCaptureCount
    val startedAt = tozanCaptureStartedAt
    if (startedAt == null || kotlin.math.abs(rawPitch - average) / average > 0.02f) {
      resetTozanPitchCapture()
      tozanCaptureStartedAt = now
    }
    if (tozanCaptureCount < tozanCaptureFrequencies.size) {
      tozanCaptureFrequencies[tozanCaptureCount++] = rawPitch
      tozanCaptureFrequencySum += rawPitch
    }

    val captureStart = tozanCaptureStartedAt ?: now
    if (now - captureStart < 2000L || tozanCaptureCount < 2) return

    val state = _uiState.value
    val baseFrequency =
      ShakuhachiPitchDatabase
        .getPitches(
          state.selectedLength,
          key.register,
          state.customPitchRange.takeIf { state.useCustomRange },
        ).find { it.note == key.baseNote }
        ?.frequency
    if (baseFrequency == null) {
      pendingTozanPitchKey = null
      _uiState.value = state.copy(tozanPitchCaptureActive = false, tozanPitchCaptureMessage = "Could not find the base pitch")
      return
    }

    val entry =
      runCatching {
        TozanPitchCalibration.capture(
          key,
          baseFrequency,
          tozanCaptureFrequencies.take(tozanCaptureCount).toList(),
        )
      }.getOrElse {
        pendingTozanPitchKey = null
        _uiState.value =
          state.copy(
            tozanPitchCaptureActive = false,
            tozanPitchCaptureMessage = "Captured pitch is outside the supported range",
          )
        return
      }
    val updated = state.tozanPitchCalibration.withEntry(entry)
    pendingTozanPitchKey = null
    _uiState.value =
      state.copy(
        tozanPitchCalibration = updated,
        tozanPitchCaptureActive = false,
        tozanPitchCaptureMessage = "Tozan pitch target saved",
      )
    processingScope.launch { preferences.setTozanPitchCalibration(updated) }
  }

  private fun processKskPitchCapture(
    rawPitch: Float?,
    rms: Float,
    confidence: Float,
    now: Long,
  ) {
    val key = pendingKskPitchKey ?: return
    if (rawPitch == null || rms <= 0.005f || confidence < 0.8f) {
      resetTozanPitchCapture()
      _uiState.value = _uiState.value.copy(kskPitchCaptureMessage = "Play the selected note steadily")
      return
    }

    val average = if (tozanCaptureCount == 0) rawPitch else tozanCaptureFrequencySum / tozanCaptureCount
    val startedAt = tozanCaptureStartedAt
    if (startedAt == null || kotlin.math.abs(rawPitch - average) / average > 0.02f) {
      resetTozanPitchCapture()
      tozanCaptureStartedAt = now
    }
    if (tozanCaptureCount < tozanCaptureFrequencies.size) {
      tozanCaptureFrequencies[tozanCaptureCount++] = rawPitch
      tozanCaptureFrequencySum += rawPitch
    }

    val captureStart = tozanCaptureStartedAt ?: now
    if (now - captureStart < 2000L || tozanCaptureCount < 2) return

    val state = _uiState.value
    val fallbackFrequency =
      ShakuhachiPitchDatabase
        .getPitches(
          state.selectedLength,
          key.register,
          state.customPitchRange.takeIf { state.useCustomRange },
          includeKskSpecificNotes = true,
        ).find { it.note == key.note }
        ?.frequency
    if (fallbackFrequency == null) {
      pendingKskPitchKey = null
      _uiState.value = state.copy(kskPitchCaptureActive = false, kskPitchCaptureMessage = "Could not find the fallback pitch")
      return
    }

    val entry =
      runCatching {
        KskPitchCalibration.capture(key, fallbackFrequency, tozanCaptureFrequencies.take(tozanCaptureCount).toList())
      }.getOrElse {
        pendingKskPitchKey = null
        _uiState.value =
          state.copy(
            kskPitchCaptureActive = false,
            kskPitchCaptureMessage = "Captured pitch is outside the supported range",
          )
        return
      }
    val updated = state.kskPitchCalibration.withEntry(entry)
    pendingKskPitchKey = null
    _uiState.value =
      state.copy(
        kskPitchCalibration = updated,
        kskPitchCaptureActive = false,
        kskPitchCaptureMessage = "KSK pitch target saved",
      )
    processingScope.launch { preferences.setKskPitchCalibration(updated) }
  }

  private fun processInstrumentPitchCapture(
    rawPitch: Float?,
    rms: Float,
    confidence: Float,
    now: Long,
  ) {
    val key = pendingInstrumentPitchKey ?: return
    if (rawPitch == null || rms <= 0.005f || confidence < 0.8f) {
      resetTozanPitchCapture()
      _uiState.value = _uiState.value.copy(instrumentPitchCaptureMessage = "Play the selected note steadily")
      return
    }

    val average = if (tozanCaptureCount == 0) rawPitch else tozanCaptureFrequencySum / tozanCaptureCount
    val startedAt = tozanCaptureStartedAt
    if (startedAt == null || kotlin.math.abs(rawPitch - average) / average > 0.02f) {
      resetTozanPitchCapture()
      tozanCaptureStartedAt = now
    }
    if (tozanCaptureCount < tozanCaptureFrequencies.size) {
      tozanCaptureFrequencies[tozanCaptureCount++] = rawPitch
      tozanCaptureFrequencySum += rawPitch
    }

    val captureStart = tozanCaptureStartedAt ?: now
    if (now - captureStart < 2000L || tozanCaptureCount < 2) return

    val state = _uiState.value
    val fallbackFrequency =
      ShakuhachiPitchDatabase
        .getPitches(
          key.length,
          key.register,
          state.customPitchRange.takeIf { state.useCustomRange },
          includeKskSpecificNotes = state.notationSettings?.noteGlyphSet?.supportsU() == true,
        ).find { it.note == key.note }
        ?.frequency
    if (fallbackFrequency == null) {
      pendingInstrumentPitchKey = null
      _uiState.value =
        state.copy(instrumentPitchCaptureActive = false, instrumentPitchCaptureMessage = "Could not find the fallback pitch")
      return
    }
    val capturedFrequency = tozanCaptureFrequencySum / tozanCaptureCount
    if (
      !ShakuhachiPitchDatabase.matchesPitch(
        capturedFrequency,
        key.note,
        key.length,
        key.register,
        state.customPitchRange.takeIf { state.useCustomRange },
        state.notationSettings?.noteGlyphSet?.supportsU() == true,
      )
    ) {
      pendingInstrumentPitchKey = null
      resetTozanPitchCapture()
      _uiState.value =
        state.copy(
          instrumentPitchCaptureActive = false,
          instrumentPitchCaptureMessage = "Detected pitch does not match the selected note",
        )
      return
    }
    val entry =
      runCatching {
        InstrumentPitchCalibration.capture(
          key,
          fallbackFrequency,
          tozanCaptureFrequencies.take(tozanCaptureCount).toList(),
        )
      }.getOrElse {
        pendingInstrumentPitchKey = null
        _uiState.value =
          state.copy(
            instrumentPitchCaptureActive = false,
            instrumentPitchCaptureMessage = "Captured pitch is outside the supported range",
          )
        return
      }
    val updated = state.instrumentPitchCalibration.withEntry(entry)
    pendingInstrumentPitchKey = null
    _uiState.value =
      state.copy(
        instrumentPitchCalibration = updated,
        instrumentPitchCaptureActive = false,
        instrumentPitchCaptureMessage = "Instrument pitch target saved",
      )
    updateAvailablePitches()
    processingScope.launch { preferences.setInstrumentPitchCalibration(updated) }
  }

  private fun updateAvailablePitches() {
    val state = _uiState.value
    val pitches =
      ShakuhachiPitchDatabase.getPitches(
        state.selectedLength,
        state.selectedRegister,
        state.customPitchRange.takeIf { state.useCustomRange },
        state.notationSettings?.noteGlyphSet?.supportsU() == true,
        state.instrumentPitchCalibration,
      )
    _uiState.value =
      state.copy(
        availablePitches = pitches,
        minimumPitchFrequency = pitches.minOfOrNull { it.frequency } ?: 80f,
        maximumPitchFrequency = pitches.maxOfOrNull { it.frequency } ?: 2500f,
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
  val customPitchRange: CustomPitchRange? = null,
  val useCustomRange: Boolean = false,
  val calibrating: Boolean = false,
  val calibrationStep: Int = 0,
  val statusMessage: String = "Ready to tune",
  val showPermissionDialog: Boolean = false,
  val showError: Boolean = false,
  val upperNote: Pitch? = null,
  val currentNote: Pitch? = null,
  val lowerNote: Pitch? = null,
  val notationSettings: NotationSettings? = null,
  val minimumPitchFrequency: Float = 80f,
  val maximumPitchFrequency: Float = 2500f,
  val clarity: Float = 0.0f,
  val tozanPitchCalibration: TozanPitchCalibration = TozanPitchCalibration(),
  val tozanPitchCaptureActive: Boolean = false,
  val tozanPitchCaptureMessage: String = "",
  val kskPitchCalibration: KskPitchCalibration = KskPitchCalibration(),
  val kskPitchCaptureActive: Boolean = false,
  val kskPitchCaptureMessage: String = "",
  val instrumentPitchCalibration: InstrumentPitchCalibration = InstrumentPitchCalibration.EMPTY,
  val selectedInstrumentPitchNote: ShakuhachiNote = ShakuhachiNote.RO,
  val instrumentPitchCaptureActive: Boolean = false,
  val instrumentPitchCaptureMessage: String = "",
)
