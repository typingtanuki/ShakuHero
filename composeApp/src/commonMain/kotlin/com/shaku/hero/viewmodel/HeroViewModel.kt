package com.shaku.hero.viewmodel

import androidx.lifecycle.ViewModel
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.ExpectedNoteDetector
import com.shaku.hero.audio.FluteTranscriptionEngine
import com.shaku.hero.audio.GoertzelNoteDetector
import com.shaku.hero.audio.MonotonicTime
import com.shaku.hero.audio.PerformanceTakeRecorder
import com.shaku.hero.audio.SampleClockTonePlayer
import com.shaku.hero.audio.SongToneStyle
import com.shaku.hero.audio.TONE_OUTPUT_FAILURE_TITLE
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.audio.TranscriptionLengthMode
import com.shaku.hero.audio.elapsedMillisecondsSince
import com.shaku.hero.audio.playNoteWithExpressionCurve
import com.shaku.hero.audio.samplesForDurationMs
import com.shaku.hero.audio.toneOutputFailureMessage
import com.shaku.hero.audio.withPhraseBreathPauses
import com.shaku.hero.data.AnnotationDraftStorage
import com.shaku.hero.data.AppPreferences
import com.shaku.hero.data.AudioAnnotationDraft
import com.shaku.hero.data.CustomPitchRange
import com.shaku.hero.data.InstrumentPitchCalibration
import com.shaku.hero.data.KskPitchCalibration
import com.shaku.hero.data.MidiImportFailureKind
import com.shaku.hero.data.MidiNoteSimplificationMode
import com.shaku.hero.data.MidiPitchFitMode
import com.shaku.hero.data.MidiTrackCandidate
import com.shaku.hero.data.MidiTrackRejection
import com.shaku.hero.data.PerformanceTake
import com.shaku.hero.data.PerformanceTakeStorage
import com.shaku.hero.data.SavedSongLoadIssue
import com.shaku.hero.data.SavedSongLoadResult
import com.shaku.hero.data.SavedSongStorage
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.ShakuhachiSongDatabase
import com.shaku.hero.data.SongNotationMetadata
import com.shaku.hero.data.SongNotationParser
import com.shaku.hero.data.SongShareService
import com.shaku.hero.data.SongSource
import com.shaku.hero.data.TozanPitchCalibration
import com.shaku.hero.data.matchesSearchQuery
import com.shaku.hero.data.newSavedSongId
import com.shaku.hero.data.notation.NotationPreset
import com.shaku.hero.data.notation.NotationPresetId
import com.shaku.hero.data.notation.NotationSettings
import com.shaku.hero.data.notation.NoteLayout
import com.shaku.hero.data.notation.ShakuhachiNotation
import com.shaku.hero.data.notation.supportsU
import com.shaku.hero.data.notation.withSharedAppearanceFrom
import com.shaku.hero.data.requiresTozanCalibration
import com.shaku.hero.data.resolvePitchTarget
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import com.shaku.hero.data.shaku.restoreMeasuredDurationsIfUnchanged
import com.shaku.hero.ui.components.HeroSettingsUiState
import com.shaku.hero.ui.components.SongImportUiState
import com.shaku.hero.ui.components.SongPlaybackUiState
import com.shaku.hero.ui.components.SongSelectionUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sqrt

internal fun nextPlayAlongNoteIndex(
  currentIndex: Int,
  notes: List<ShakuhachiNoteWithRegister>,
  loopStartIndex: Int?,
  loopEndIndex: Int?,
): Int? {
  val loopStart = loopStartIndex?.takeIf { it in notes.indices }
  val loopEnd = loopEndIndex?.takeIf { end -> loopStart != null && end in loopStart..notes.lastIndex }
  if (loopStart != null && loopEnd != null && currentIndex >= loopEnd) return loopStart

  var nextIndex = currentIndex + 1
  val endIndex = loopEnd ?: notes.lastIndex
  while (nextIndex <= endIndex && notes[nextIndex].note == ShakuhachiNote.PHRASE_END && notes[nextIndex].noteDuration == 0) {
    nextIndex++
  }
  return nextIndex.takeIf { it <= endIndex }
}

private const val PIECE_LEARNING_NEAR_MISS_CENTS = 250.0
private const val PIECE_LEARNING_REARTICULATION_CENTS = 35.0

internal fun nextPieceLearningNoteIndex(
  currentIndex: Int,
  notes: List<ShakuhachiNoteWithRegister>,
  loopStartIndex: Int?,
  loopEndIndex: Int?,
): Int? {
  var nextIndex = nextPlayAlongNoteIndex(currentIndex, notes, loopStartIndex, loopEndIndex)
  var checkedNotes = 0
  while (nextIndex != null && checkedNotes < notes.size) {
    val note = notes[nextIndex].note
    if (note != ShakuhachiNote.REST && note != ShakuhachiNote.PHRASE_END) return nextIndex
    nextIndex = nextPlayAlongNoteIndex(nextIndex, notes, loopStartIndex, loopEndIndex)
    checkedNotes++
  }
  return null
}

private fun firstPieceLearningNoteIndex(
  startIndex: Int,
  notes: List<ShakuhachiNoteWithRegister>,
): Int? {
  if (notes.isEmpty()) return null
  val firstIndex = startIndex.coerceIn(0, notes.lastIndex)
  for (index in firstIndex..notes.lastIndex) {
    val note = notes[index].note
    if (note != ShakuhachiNote.REST && note != ShakuhachiNote.PHRASE_END) return index
  }
  return null
}

private fun centsDifference(
  frequency: Float,
  referenceFrequency: Float,
): Double {
  if (frequency <= 0f || referenceFrequency <= 0f) return Double.POSITIVE_INFINITY
  return abs(1_200.0 * ln(frequency.toDouble() / referenceFrequency.toDouble()) / ln(2.0))
}

/**
 * UI State for Hero Mode
 */
data class HeroUiState(
  val showSongSelection: Boolean = true,
  val showSongPlayback: Boolean = false,
  val showAnnotationWorkspace: Boolean = false,
  val showNotationEditor: Boolean = false,
  val notationPreviewNotes: List<ShakuhachiNoteWithRegister> = emptyList(),
  val notationEditorError: String? = null,
  val transcriptionLengthWarning: String? = null,
  val annotationDraftId: String? = null,
  override val availableSongs: List<ShakuhachiSong> = emptyList(),
  override val savedSongs: List<ShakuhachiSong> = emptyList(),
  override val savedSongLoadIssues: List<SavedSongLoadIssue> = emptyList(),
  override val midiLoadProgress: Triple<String, Int, Int>? = null,
  override val selectedSong: ShakuhachiSong? = null,
  override val songToneStyle: SongToneStyle = SongToneStyle.NEUTRAL,
  override val songNotes: List<ShakuhachiNoteWithRegister> = emptyList(),
  override val currentNoteIndex: Int = 0,
  override val playbackNoteIndex: Int = -1,
  override val playbackProgress: Float = 0f,
  override val isPlaybackInPause: Boolean = false,
  override val playAlongNoteIndex: Int = -1,
  override val playAlongProgress: Float = 0f,
  override val isPlayAlongInPause: Boolean = false,
  override val totalNotes: Int = 0,
  override val isPlaying: Boolean = false,
  override val isListening: Boolean = false,
  override val lastDetectedPitch: Pair<String, Float>? = null,
  override val pitchProximity: Float = 0.0f,
  override val selectedLength: ShakuhachiLength = ShakuhachiLength.L_1_8,
  override val lengthSelectionMode: TranscriptionLengthMode = TranscriptionLengthMode.KNOWN_LENGTH,
  override val customPitchRange: CustomPitchRange? = null,
  val tozanPitchCalibration: TozanPitchCalibration = TozanPitchCalibration(),
  val kskPitchCalibration: KskPitchCalibration = KskPitchCalibration(),
  val instrumentPitchCalibration: InstrumentPitchCalibration = InstrumentPitchCalibration.EMPTY,
  override val useCustomRange: Boolean = false,
  val statusMessage: String = "Ready to play",
  val showPermissionDialog: Boolean = false,
  val showError: Boolean = false,
  override val bpm: Int = 80,
  override val loopStartIndex: Int? = null,
  override val loopEndIndex: Int? = null,
  override val isDynamic: Boolean = false,
  val isChallengeMode: Boolean = false,
  override val countdownSeconds: Int = 0,
  override val isMicrophoneEnabled: Boolean = false,
  override val filters: DifficultyFilters = DifficultyFilters(),
  override val searchQuery: String = "",
  override val noteCorrectDurationProgress: Map<Int, Float> = emptyMap(),
  override val songStringInput: String = "",
  override val importedMidiTracks: List<MidiTrackCandidate> = emptyList(),
  override val importedMidiRejections: List<MidiTrackRejection> = emptyList(),
  override val midiNoteSimplificationMode: MidiNoteSimplificationMode = MidiNoteSimplificationMode.PRESERVE_ATTACKS,
  override val midiPitchFitMode: MidiPitchFitMode = MidiPitchFitMode.BEST_FIT,
  override val previewingMidiTrackId: String? = null,
  override val isImportingFile: Boolean = false,
  override val importedFileName: String? = null,
  override val errorTitle: String? = null,
  override val errorMessage: String? = null,
  override val notation: NotationSettings = NotationPreset.Kinko.toSettings(),
  val customNotation: NotationSettings = NotationPreset.Kinko.toSettings(),
  override val leadInUnits: Int = 16,
  override val showSilentBeatMarkers: Boolean = true,
  val isPieceLearningMode: Boolean = false,
  val pieceLearningStartIndex: Int = 0,
  override val canTogglePerformanceTakeControls: Boolean = true,
  override val showPerformanceTakeControls: Boolean = false,
  override val hasPerformanceTake: Boolean = false,
  override val isRecordingTake: Boolean = false,
  override val isSavingPerformanceTake: Boolean = false,
  override val isPlayingTake: Boolean = false,
  override val performanceTakeDurationMs: Long = 0L,
  override val performanceTakeMix: Float = 0.5f,
) : SongSelectionUiState,
  SongPlaybackUiState,
  HeroSettingsUiState,
  SongImportUiState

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
  // Expected-note detector for playalong/challenge modes.
  private val expectedNoteDetector: ExpectedNoteDetector,
  private val preferences: AppPreferences,
  private val songDatabase: ShakuhachiSongDatabase,
  private val savedSongStorage: SavedSongStorage,
  private val songShareService: SongShareService,
  private val tonePlayer: TonePlayer? = null,
  private val playbackWaitScale: Float = 1f,
  private val expectedNoteDetectorFactory: (Float) -> ExpectedNoteDetector = {
    GoertzelNoteDetector(volumeThreshold = it, useYinGuard = true)
  },
  private val recoveryWaitScale: Float = 1f,
  private val performanceTakeStorage: PerformanceTakeStorage? = null,
  private val annotationDraftStorage: AnnotationDraftStorage? = null,
) : ViewModel() {
  private val _uiState = MutableStateFlow(HeroUiState())
  val uiState: StateFlow<HeroUiState> = _uiState.asStateFlow()

  private var audioProcessingJob: Job? = null
  private var songSelectionJob: Job? = null
  private var fileImportJob: Job? = null
  private var importedMidiFilePath: String? = null
  private var importedMidiDisplayName: String? = null
  private var songSelectionGeneration = 0L
  private var midiPreviewJob: Job? = null
  private val processingScope = CoroutineScope(Dispatchers.Default)
  private var pitchMatchPrecision: Float = 0.8f
  private var volumeThreshold: Float = 5.0f
  private var useCustomRangePreference = false
  private var lastExpectedFrequency: Float? = null
  private var activeNoteDetector: ExpectedNoteDetector = expectedNoteDetector
  private var isMicrophonePracticeActive = false
  private var wrongDetectionStreak = 0
  private var recoveryJob: Job? = null
  private var isRecoveringMistake = false
  private var pieceLearningAwaitingRearticulation = false

  private var currentNoteIndex: Int = 0
  private var isPaused: Boolean = false
  private var hasPlayedOnce: Boolean = false
  private var playJob: Job? = null
  private var performanceTakeRecorder: PerformanceTakeRecorder? = null
  private var pendingPerformanceTakeStart = false

  @Volatile
  private var activePerformanceTake: PerformanceTake? = null
  private val unsavedPerformanceTakes = MutableStateFlow<Map<String, PerformanceTake>>(emptyMap())
  private var isTakeReplayMode = false
  private var takeReplayTempoScale = 1f

  init {
    setupAudioCaptureMonitoring()
    processingScope.launch {
      loadSongs()
    }

    processingScope.launch {
      preferences.showSilentBeatMarkers.collectLatest { show ->
        _uiState.update { it.copy(showSilentBeatMarkers = show) }
      }
    }

    processingScope.launch {
      preferences.notation.collectLatest { notation ->
        _uiState.update { state ->
          state.copy(
            notation =
              if (notation.layout == NoteLayout.DYNAMIC) {
                notation.copy(layout = NoteLayout.CARD)
              } else {
                notation
              },
          )
        }
      }
    }

    processingScope.launch {
      preferences.customNotation.collectLatest { customNotation ->
        _uiState.update { it.copy(customNotation = customNotation) }
      }
    }

    processingScope.launch {
      preferences.shakuhachiLength.collectLatest { length ->
        _uiState.update { it.copy(selectedLength = length) }
      }
    }

    processingScope.launch {
      preferences.customPitchRange.collectLatest { range ->
        _uiState.update {
          it.copy(customPitchRange = range, useCustomRange = useCustomRangePreference && range != null)
        }
      }
    }

    processingScope.launch {
      preferences.useCustomPitchRange.collectLatest { enabled ->
        useCustomRangePreference = enabled
        _uiState.update { it.copy(useCustomRange = enabled && it.customPitchRange != null) }
      }
    }

    processingScope.launch {
      preferences.tozanPitchCalibration.collectLatest { calibration ->
        _uiState.update { it.copy(tozanPitchCalibration = calibration) }
      }
    }

    processingScope.launch {
      preferences.kskPitchCalibration.collectLatest { calibration ->
        _uiState.update { it.copy(kskPitchCalibration = calibration) }
      }
    }
    processingScope.launch {
      preferences.instrumentPitchCalibration.collectLatest { calibration ->
        _uiState.update { it.copy(instrumentPitchCalibration = calibration) }
      }
    }

    processingScope.launch {
      preferences.pitchMatchPrecision.collectLatest { precision ->
        pitchMatchPrecision = precision.coerceIn(0f, 1f)
      }
    }

    processingScope.launch {
      preferences.volumeThreshold.collectLatest { threshold ->
        volumeThreshold = threshold.coerceIn(0.0f, 100.0f)
      }
    }
  }

  fun setLoopStart() {
    setLoopStartAt(_uiState.value.currentNoteIndex)
  }

  fun setLoopStartAt(index: Int) {
    val note =
      _uiState.value
        .songNotes
        .getOrNull(index)
        ?.note ?: return
    if (note == ShakuhachiNote.REST || note == ShakuhachiNote.PHRASE_END) return
    _uiState.update { it.copy(loopStartIndex = index, loopEndIndex = it.loopEndIndex?.takeIf { end -> end >= index }) }
  }

  fun setLoopEnd() {
    setLoopEndAt(_uiState.value.currentNoteIndex)
  }

  fun setLoopEndAt(index: Int) {
    val note =
      _uiState.value
        .songNotes
        .getOrNull(index)
        ?.note ?: return
    if (note == ShakuhachiNote.REST || note == ShakuhachiNote.PHRASE_END) return
    _uiState.update { it.copy(loopEndIndex = index.takeIf { end -> it.loopStartIndex?.let { start -> end >= start } == true }) }
  }

  fun clearLoop() {
    _uiState.update { it.copy(loopStartIndex = null, loopEndIndex = null) }
  }

  fun setBpm(newBpm: Int) {
    _uiState.update {
      it.copy(
        bpm =
          newBpm.coerceIn(20, FluteTranscriptionEngine.TranscriptionConfig.MAX_BPM),
      )
    }
  }

  fun setShowSilentBeatMarkers(show: Boolean) {
    processingScope.launch { preferences.setShowSilentBeatMarkers(show) }
  }

  fun setSongToneStyle(style: SongToneStyle) {
    _uiState.value = _uiState.value.copy(songToneStyle = style)
  }

  fun setNotation(notation: NotationSettings?) {
    processingScope.launch {
      val targetNotation =
        if (notation == null) {
          var custom = _uiState.value.customNotation
          if (custom.layout == NoteLayout.DYNAMIC) {
            custom = custom.copy(layout = NoteLayout.CARD)
          }
          custom
        } else {
          if (notation.layout == NoteLayout.DYNAMIC) {
            notation.copy(layout = NoteLayout.CARD)
          } else {
            notation
          }
        }
      val activeAppearance = _uiState.value.notation
      val selectedNotation = targetNotation.withSharedAppearanceFrom(activeAppearance)
      preferences.setNotation(selectedNotation)
      _uiState.update { it.copy(notation = selectedNotation) }
    }
  }

  private suspend fun loadSongs() {
    val songs =
      songDatabase.getAllSongs { file, current, total ->
        _uiState.update { it.copy(midiLoadProgress = Triple(file, current, total)) }
      }
    val savedSongResult =
      runCatching { savedSongStorage.loadWithIssues() }
        .getOrElse {
          showError("Saved Songs Error", it.message ?: "Could not load saved songs.")
          SavedSongLoadResult(emptyList(), emptyList())
        }
    _uiState.update {
      it.copy(
        availableSongs = songs,
        savedSongs = savedSongResult.songs,
        savedSongLoadIssues = savedSongResult.issues,
        midiLoadProgress = null,
      )
    }
    reloadSongsWithFilters()
  }

  fun saveSelectedSong(title: String) {
    val song = _uiState.value.selectedSong ?: return
    val normalizedTitle = title.trim()
    if (normalizedTitle.isBlank()) {
      showError("Save Failed", "Enter a title for the song.")
      return
    }
    val savedSong =
      song.copy(
        id = newSavedSongId(),
        title = normalizedTitle,
        source = SongSource.BUNDLED,
        notationResourcePath = null,
      )
    processingScope.launch {
      try {
        savedSongStorage.save(savedSong)
        _uiState.value =
          _uiState.value.copy(
            selectedSong = savedSong,
            savedSongs = (_uiState.value.savedSongs + savedSong).sortedBy { it.title.lowercase() },
          )
      } catch (e: Exception) {
        showError("Save Failed", e.message ?: "Could not save the song.")
      }
    }
  }

  fun shareSelectedSong() {
    val song = _uiState.value.selectedSong ?: return
    try {
      songShareService.share(song.title, SongNotationParser.toNotationExportText(song, _uiState.value.notation.noteGlyphSet))
    } catch (e: Exception) {
      showError("Share Failed", e.message ?: "Could not share the song.")
    }
  }

  fun deleteSavedSong(songId: String) {
    processingScope.launch {
      try {
        savedSongStorage.delete(songId)
        val deletedSong = _uiState.value.savedSongs.firstOrNull { it.id == songId }
        val remainingSongs = _uiState.value.savedSongs.filterNot { it.id == songId }
        _uiState.value = _uiState.value.copy(savedSongs = remainingSongs)
      } catch (e: Exception) {
        showError("Delete Failed", e.message ?: "Could not delete the saved song.")
      }
    }
  }

  fun selectSong(song: ShakuhachiSong) {
    stopMidiPreview()
    val generation = ++songSelectionGeneration
    songSelectionJob?.cancel()
    if (isMicrophonePracticeActive) stopMicrophone()
    playJob?.cancel()
    playJob = null
    isPaused = false
    pendingPerformanceTakeStart = false
    finishPerformanceTakeRecording()
    tonePlayer?.stopTakePlayback()
    tonePlayer?.stopTone()
    activePerformanceTake = null
    isTakeReplayMode = false
    recoveryJob?.cancel()
    recoveryJob = null
    isRecoveringMistake = false
    pieceLearningAwaitingRearticulation = false
    println("Selecting song: ${song.title}")
    songSelectionJob =
      processingScope.launch {
        val playableSong =
          try {
            withContext(Dispatchers.Default) { songDatabase.loadSongForPlayback(song) }
          } catch (error: CancellationException) {
            throw error
          } catch (error: Exception) {
            showError("Song Load Failed", error.message ?: "Could not load the imported notation.")
            return@launch
          }
        val outputFailure = tonePlayer?.prepare()?.exceptionOrNull()
        val songNotes = playableSong.withPhraseBreathPauses().notes
        val savedTake =
          unsavedPerformanceTakes.value[playableSong.id]
            ?: runCatching {
              performanceTakeStorage?.let { storage -> withContext(Dispatchers.IO) { storage.load(playableSong.id) } }
            }.getOrNull()
        currentCoroutineContext().ensureActive()
        withContext(Dispatchers.Main.immediate) {
          if (generation == songSelectionGeneration) {
            applySongSelection(playableSong, songNotes, savedTake)
            outputFailure?.let { failure ->
              showError(TONE_OUTPUT_FAILURE_TITLE, toneOutputFailureMessage(failure))
            }
          }
        }
      }
  }

  private fun applySongSelection(
    song: ShakuhachiSong,
    songNotes: List<ShakuhachiNoteWithRegister>,
    savedTake: PerformanceTake?,
  ) {
    activePerformanceTake = savedTake
    _uiState.value =
      _uiState.value.copy(
        selectedSong = song,
        showSongSelection = false,
        showSongPlayback = true,
        showNotationEditor = false,
        isPlaying = false,
        songNotes = songNotes,
        currentNoteIndex = 0,
        playbackNoteIndex = 0,
        playAlongNoteIndex = -1,
        loopStartIndex = null,
        loopEndIndex = null,
        totalNotes = songNotes.size,
        noteCorrectDurationProgress = emptyMap(),
        hasPerformanceTake = savedTake != null,
        isRecordingTake = false,
        isPlayingTake = false,
        performanceTakeDurationMs = savedTake?.durationMs ?: 0L,
        pieceLearningStartIndex =
          if (_uiState.value.isPieceLearningMode) {
            songNotes.indexOfFirst { it.note != ShakuhachiNote.REST && it.note != ShakuhachiNote.PHRASE_END }.coerceAtLeast(0)
          } else {
            0
          },
      )
    currentNoteIndex = 0
    hasPlayedOnce = false
  }

  fun playSongByMachine() {
    stopMidiPreview()
    playJob?.cancel()
    playJob =
      processingScope.launch {
        val outputFailure = tonePlayer?.prepare()?.exceptionOrNull()
        if (outputFailure != null) {
          showError(TONE_OUTPUT_FAILURE_TITLE, toneOutputFailureMessage(outputFailure))
          return@launch
        }
        startSongPlayback()
      }
  }

  private fun startSongPlayback() {
    val resuming = isPaused
    if (isPaused) {
      isPaused = false
    } else if (!hasPlayedOnce) {
      // Starting from beginning or selected note
      _uiState.value =
        _uiState.value.copy(
          playbackNoteIndex = currentNoteIndex,
          playbackProgress = if (isTakeReplayMode) activePerformanceTake?.startNoteProgress ?: 0f else 0f,
          isPlaybackInPause = false,
        )
    } else {
      currentNoteIndex = 0
      _uiState.value =
        _uiState.value.copy(
          playbackNoteIndex = 0,
          playbackProgress = 0f,
          isPlaybackInPause = false,
          noteCorrectDurationProgress = emptyMap(),
        )
    }

    hasPlayedOnce = true
    if (resuming && _uiState.value.isRecordingTake) performanceTakeRecorder?.let(::observePerformanceTake)

    playJob =
      processingScope.launch {
        val sourceSong = _uiState.value.selectedSong ?: return@launch
        val song = sourceSong.withPhraseBreathPauses()
        val notes = song.notes
        val noteStartPositions = DoubleArray(notes.size) { index -> song.noteStartInSixteenths(index) }
        val sampleClockPlayer = tonePlayer as? SampleClockTonePlayer
        if (isTakeReplayMode && resuming) tonePlayer?.resumeTakePlayback()
        _uiState.value = _uiState.value.copy(isPlaying = true, isPlayingTake = isTakeReplayMode)

        val loopRange =
          _uiState.value.loopStartIndex?.let { start ->
            _uiState.value.loopEndIndex
              ?.takeIf { end -> end >= start }
              ?.let { end -> start..end }
          }
        val playbackStart =
          if (loopRange != null) {
            if (resuming) _uiState.value.playbackNoteIndex.coerceIn(loopRange.first, loopRange.last) else loopRange.first
          } else {
            if (_uiState.value.playbackNoteIndex < 0) 0 else _uiState.value.playbackNoteIndex
          }
        val leadingSilenceInSixteenths =
          if (playbackStart == 0 && (!resuming || _uiState.value.playbackNoteIndex < 0)) {
            noteStartPositions.firstOrNull()?.coerceAtLeast(0.0) ?: 0.0
          } else {
            0.0
          }
        val leadingSilenceMs =
          (
            song.durationMsAt(0.0, leadingSilenceInSixteenths, _uiState.value.bpm.toFloat()) *
              (if (isTakeReplayMode) takeReplayTempoScale else 1f) *
              playbackWaitScale
          ).toLong()
        if (leadingSilenceMs > 0L) {
          val leadingSilenceProgress =
            if (resuming && _uiState.value.playbackNoteIndex < 0 && _uiState.value.isPlaybackInPause) {
              _uiState.value.playbackProgress
            } else {
              0f
            }
          val remainingLeadingSilenceMs = (leadingSilenceMs * (1f - leadingSilenceProgress)).toLong()
          _uiState.value =
            _uiState.value.copy(
              currentNoteIndex = 0,
              playbackNoteIndex = -1,
              isPlaybackInPause = true,
              playbackProgress = leadingSilenceProgress,
            )
          val leadingSilenceStartSample = sampleClockPlayer?.currentSamplePosition()
          val leadingSilenceEndSample =
            sampleClockPlayer?.let { player ->
              leadingSilenceStartSample?.plus(player.samplesForDurationMs(remainingLeadingSilenceMs.toDouble()))
            }
          val leadingSilenceStartTime = MonotonicTime.nowMs()
          val leadingSilenceEndTime = leadingSilenceStartTime + remainingLeadingSilenceMs
          while (
            (
              sampleClockPlayer?.let { player ->
                leadingSilenceEndSample != null && player.currentSamplePosition() < leadingSilenceEndSample
              } ?: (MonotonicTime.nowMs() < leadingSilenceEndTime)
            ) &&
            _uiState.value.isPlaying &&
            _uiState.value.playbackNoteIndex < 0
          ) {
            val elapsedMs =
              sampleClockPlayer?.elapsedMillisecondsSince(leadingSilenceStartSample ?: 0L)
                ?: (MonotonicTime.nowMs() - leadingSilenceStartTime)
            _uiState.value =
              _uiState.value.copy(
                playbackProgress = (leadingSilenceProgress + elapsedMs.toFloat() / leadingSilenceMs).coerceAtMost(1f),
              )
            delay(16)
          }
          if (_uiState.value.isPlaying && _uiState.value.playbackNoteIndex < 0) {
            _uiState.value =
              _uiState.value.copy(playbackNoteIndex = 0, isPlaybackInPause = false, playbackProgress = 0f)
          }
        }
        while (_uiState.value.isPlaying || _uiState.value.playbackNoteIndex == playbackStart) {
          for (noteIndex in playbackStart..(loopRange?.last ?: notes.lastIndex)) {
            val noteWithRegister = notes[noteIndex]
            val isPhraseEnd = noteWithRegister.note == ShakuhachiNote.PHRASE_END
            if (isPhraseEnd && noteWithRegister.noteDuration == 0) {
              _uiState.value = _uiState.value.copy(playbackNoteIndex = noteIndex, playbackProgress = 1f)
              continue
            }

            val isRest = noteWithRegister.note == ShakuhachiNote.REST || isPhraseEnd

            // If we were in the middle of a note/pause, handle progress
            val startNoteProgress =
              if (noteIndex == _uiState.value.playbackNoteIndex) {
                _uiState.value.playbackProgress
              } else {
                0f
              }

            currentNoteIndex = noteIndex

            val fullNoteDurationInSixteenths = song.noteDurationInSixteenths(noteIndex)
            val audibleNoteDurationInSixteenths = song.audibleNoteDurationInSixteenths(noteIndex)
            val unscaledNoteDurationMs =
              song
                .durationMsAt(
                  noteStartPositions[noteIndex],
                  song.noteDurationInSixteenths(noteIndex),
                  _uiState.value.bpm.toFloat(),
                  noteWithRegister.measuredDurationMs.takeIf { song.kinkoScoreTiming == null },
                ).coerceAtLeast(1L)
            val noteDurationMs = (unscaledNoteDurationMs * if (isTakeReplayMode) takeReplayTempoScale else 1f).toLong().coerceAtLeast(1L)
            val toneDurationMs =
              if (audibleNoteDurationInSixteenths < fullNoteDurationInSixteenths) {
                (noteDurationMs * audibleNoteDurationInSixteenths / fullNoteDurationInSixteenths).toLong().coerceAtLeast(1L)
              } else {
                noteDurationMs
              }
            val toneStartProgress =
              if (toneDurationMs < noteDurationMs) {
                (noteDurationMs * startNoteProgress / toneDurationMs).coerceIn(0f, 1f)
              } else {
                startNoteProgress
              }

            var toneJob: Job? = null
            if (!isRest) {
              val state = _uiState.value
              val pitch =
                ShakuhachiPitchDatabase.resolvePitchTarget(
                  noteWithRegister,
                  state.selectedLength,
                  state.customPitchRange.takeIf { state.useCustomRange },
                  state.tozanPitchCalibration,
                  state.kskPitchCalibration,
                  state.notation.presetId == NotationPresetId.KSK,
                  state.instrumentPitchCalibration,
                  includeKskU = state.notation.noteGlyphSet.supportsU(),
                )

              if (pitch != null && tonePlayer != null) {
                toneJob =
                  launch {
                    tonePlayer.playNoteWithExpressionCurve(
                      frequency = pitch.frequency,
                      note =
                        noteWithRegister
                          .volumeSegment(0.0, 1.0)
                          .copy(
                            noteDuration = song.noteDurationInSixteenths(noteIndex).toInt(),
                            measuredDurationMs = noteWithRegister.measuredDurationMs.takeIf { song.kinkoScoreTiming == null },
                          ),
                      song = song,
                      noteStartInSixteenths = noteStartPositions[noteIndex],
                      bpm = _uiState.value.bpm,
                      durationMs = toneDurationMs,
                      startProgress = toneStartProgress,
                      waitScale = playbackWaitScale,
                      style = state.songToneStyle,
                      repeatArticulation =
                        noteWithRegister.hasRepeatArticulationAfter(notes.getOrNull(noteIndex - 1)),
                    )
                  }
              } else if (pitch == null && noteWithRegister.requiresTozanCalibration()) {
                _uiState.value = _uiState.value.copy(statusMessage = "Calibrate this Tozan pitch in Tuner")
              }
            }

            yield()
            val remainingMs = (noteDurationMs * (1f - startNoteProgress)).toLong()
            val playbackStartTime = MonotonicTime.nowMs()
            val playbackEndTime = playbackStartTime + (remainingMs * playbackWaitScale).toLong()
            val playbackStartSample = sampleClockPlayer?.currentSamplePosition()
            val playbackEndSample =
              sampleClockPlayer?.let { player ->
                playbackStartSample?.plus(player.samplesForDurationMs(remainingMs * playbackWaitScale.toDouble()))
              }
            _uiState.value =
              _uiState.value.copy(
                currentNoteIndex = noteIndex,
                playbackNoteIndex = noteIndex,
                isPlaybackInPause = isRest,
                playbackProgress = startNoteProgress,
              )

            while (
              (
                sampleClockPlayer?.let { player ->
                  playbackEndSample != null && player.currentSamplePosition() < playbackEndSample
                } ?: (MonotonicTime.nowMs() < playbackEndTime)
              ) &&
              _uiState.value.isPlaying
            ) {
              if (_uiState.value.playbackNoteIndex != noteIndex) {
                break
              }
              val elapsedMs =
                sampleClockPlayer?.elapsedMillisecondsSince(playbackStartSample ?: 0L)
                  ?: (MonotonicTime.nowMs() - playbackStartTime)
              val progress =
                if (playbackWaitScale > 0f) {
                  (startNoteProgress + elapsedMs.toFloat() / (noteDurationMs * playbackWaitScale)).coerceAtMost(1f)
                } else {
                  1f
                }
              _uiState.value = _uiState.value.copy(playbackProgress = progress)
              delay(16)
            }
            if (playbackWaitScale == 0f) {
              toneJob?.join()
            } else {
              toneJob?.cancel()
            }
            if (!isRest) tonePlayer?.stopTone()
            val nextNoteStart = noteStartPositions.getOrNull(noteIndex + 1)
            val noteEnd = noteStartPositions[noteIndex] + song.noteDurationInSixteenths(noteIndex)
            if ((loopRange == null || noteIndex < loopRange.last) && nextNoteStart != null && nextNoteStart > noteEnd) {
              val gapDurationMs = song.durationMsAt(noteEnd, nextNoteStart - noteEnd, _uiState.value.bpm.toFloat())
              val replayScale = if (isTakeReplayMode) takeReplayTempoScale else 1f
              if (sampleClockPlayer != null) {
                val gapStartSample = sampleClockPlayer.currentSamplePosition()
                val gapDurationSamples =
                  sampleClockPlayer.samplesForDurationMs(
                    gapDurationMs * replayScale.toDouble() * playbackWaitScale.toDouble(),
                  )
                val gapEndSample = gapStartSample + gapDurationSamples
                while (sampleClockPlayer.currentSamplePosition() < gapEndSample && _uiState.value.isPlaying) delay(16)
              } else {
                delay((gapDurationMs * replayScale * playbackWaitScale).toLong())
              }
            }
          }
          if (loopRange == null || !_uiState.value.isPlaying) break
        }

        _uiState.value =
          _uiState.value.copy(
            isPlaying = false,
            isPlayingTake = false,
            statusMessage = "Playback finished",
          )
        if (isTakeReplayMode) tonePlayer?.stopTakePlayback()
        isTakeReplayMode = false
      }
  }

  fun stopPlaying() {
    stopMidiPreview()
    if (isMicrophonePracticeActive) stopMicrophone()
    playJob?.cancel()
    playJob = null
    isTakeReplayMode = false
    takeReplayTempoScale = 1f
    tonePlayer?.stopTakePlayback()
    audioProcessingJob?.cancel()
    audioProcessingJob = null
    isPaused = false
    tonePlayer?.stopTone()
    activeNoteDetector.reset()
    lastExpectedFrequency = null

    processingScope.launch {
      audioCapture.stopCapture()
      _uiState.value =
        _uiState.value.copy(
          isPlaying = false,
          isPlayingTake = false,
          isListening = false,
          isMicrophoneEnabled = false,
          currentNoteIndex = 0,
          playbackNoteIndex = 0,
          playbackProgress = 0f,
          playAlongNoteIndex = -1,
          playAlongProgress = 0f,
          lastDetectedPitch = null,
          pitchProximity = 0.0f,
        )
      currentNoteIndex = 0
      hasPlayedOnce = false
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
    if (isRecoveringMistake) cancelMistakeRecovery(resumeMatching = true)
    processingScope.launch {
      playJob?.cancel()
      isPaused = true
      _uiState.value = _uiState.value.copy(isPlaying = false, isPlayingTake = false)
      if (_uiState.value.isRecordingTake) audioCapture.setAudioSampleObserver(null)
      if (isTakeReplayMode) tonePlayer?.pauseTakePlayback()
      tonePlayer?.stopTone()
    }
  }

  fun onNoteClicked(index: Int) {
    processingScope.launch {
      if (_uiState.value.isPlaying) {
        pausePlaying()
      }

      val notes = _uiState.value.songNotes
      val note = notes.getOrNull(index) ?: return@launch
      if (note.note == ShakuhachiNote.PHRASE_END) return@launch

      val isRest = note.note == ShakuhachiNote.REST || note.note == ShakuhachiNote.PHRASE_END

      currentNoteIndex = index
      _uiState.value =
        _uiState.value.copy(
          currentNoteIndex = index,
          playbackNoteIndex = index,
          playAlongNoteIndex = index,
          playbackProgress = 0f,
          playAlongProgress = 0f,
          isPlaybackInPause = isRest,
          isPlayAlongInPause = isRest,
        )

      if (!isRest) {
        val state = _uiState.value
        val length = state.selectedLength
        val pitch =
          ShakuhachiPitchDatabase.resolvePitchTarget(
            note,
            length,
            state.customPitchRange.takeIf { state.useCustomRange },
            state.tozanPitchCalibration,
            state.kskPitchCalibration,
            state.notation.presetId == NotationPresetId.KSK,
            state.instrumentPitchCalibration,
            includeKskU = state.notation.noteGlyphSet.supportsU(),
          )

        if (pitch != null && tonePlayer != null) {
          val msPer16th = 60000.0 / _uiState.value.bpm / 4.0
          val durationMs = (msPer16th * note.noteDuration).toLong().coerceAtLeast(1L)
          val outputFailure = tonePlayer.prepare().exceptionOrNull()
          if (outputFailure != null) {
            showError(TONE_OUTPUT_FAILURE_TITLE, toneOutputFailureMessage(outputFailure))
            return@launch
          }
          tonePlayer.playTone(
            frequency = pitch.frequency,
            durationMs = durationMs,
            volume = 1.0f,
            attackStrength = note.attackStrength,
            releaseStrength = note.releaseStrength,
            vibrato = note.vibrato,
            tremoloAmplitude = note.tremoloAmplitude,
            pitchBend = note.pitchBend,
            decay = note.decay,
            expression = note.expression,
            brightness = note.brightness,
            aftertouch = note.aftertouch,
            portamento = note.portamento,
            repeatArticulation = note.hasRepeatArticulationAfter(state.songNotes.getOrNull(index - 1)),
          )
        } else if (pitch == null && note.requiresTozanCalibration()) {
          _uiState.value = _uiState.value.copy(statusMessage = "Calibrate this Tozan pitch in Tuner")
        }
      }
    }
  }

  fun setSearchQuery(query: String) {
    _uiState.value = _uiState.value.copy(searchQuery = query)
    processingScope.launch { reloadSongsWithFilters() }
  }

  fun setKanFilter(enabled: Boolean) {
    _uiState.value =
      _uiState.value.copy(filters = _uiState.value.filters.copy(enableKanFilter = enabled))
    processingScope.launch { reloadSongsWithFilters() }
  }

  fun setDaiKanFilter(enabled: Boolean) {
    _uiState.value =
      _uiState.value.copy(filters = _uiState.value.filters.copy(enableDaiKanFilter = enabled))
    processingScope.launch { reloadSongsWithFilters() }
  }

  fun setMeriFilter(enabled: Boolean) {
    _uiState.value =
      _uiState.value.copy(filters = _uiState.value.filters.copy(enableMeriFilter = enabled))
    processingScope.launch { reloadSongsWithFilters() }
  }

  fun setDaiMeriFilter(enabled: Boolean) {
    _uiState.value =
      _uiState.value.copy(filters = _uiState.value.filters.copy(enableDaiMeriFilter = enabled))
    processingScope.launch { reloadSongsWithFilters() }
  }

  private fun reloadSongsWithFilters() {
    val allSongs = songDatabase.getAllSongs()
    val currentFilters = _uiState.value.filters
    val query = _uiState.value.searchQuery.lowercase()
    val filteredSongs =
      allSongs.filter { song ->
        val matchesFilters = !shouldFilterSong(song, currentFilters)
        matchesFilters && song.matchesSearchQuery(query)
      }
    _uiState.update { it.copy(availableSongs = filteredSongs) }
  }

  private fun shouldFilterSong(
    song: ShakuhachiSong,
    filters: DifficultyFilters,
  ): Boolean =
    song.noteFilterSummary?.let { summary ->
      (!filters.enableMeriFilter && summary.hasMeri) ||
        (!filters.enableDaiMeriFilter && summary.hasDaiMeri) ||
        (!filters.enableKanFilter && summary.hasKan) ||
        (!filters.enableDaiKanFilter && summary.hasDaiKan)
    } ?: song.notes.any { note ->
      (!filters.enableMeriFilter && note.note.isMeri() && !note.note.isDaiMeri()) ||
        (!filters.enableDaiMeriFilter && note.note.isDaiMeri()) ||
        (!filters.enableKanFilter && note.register == ShakuhachiRegister.KAN) ||
        (!filters.enableDaiKanFilter && note.register == ShakuhachiRegister.DAI_KAN)
    }

  fun useCustomRange(enabled: Boolean) {
    val shouldEnable = enabled && _uiState.value.customPitchRange != null
    _uiState.value = _uiState.value.copy(useCustomRange = shouldEnable)
    processingScope.launch { preferences.setUseCustomPitchRange(shouldEnable) }
  }

  fun setLength(length: ShakuhachiLength) {
    _uiState.update { it.copy(selectedLength = length) }
    processingScope.launch { preferences.setShakuhachiLength(length) }
    if (_uiState.value.midiPitchFitMode == MidiPitchFitMode.SELECTED_LENGTH) reprocessImportedMidiFile()
  }

  fun setMidiNoteSimplificationMode(mode: MidiNoteSimplificationMode) {
    if (_uiState.value.midiNoteSimplificationMode == mode) return
    _uiState.update { it.copy(midiNoteSimplificationMode = mode) }
    reprocessImportedMidiFile()
  }

  fun setMidiPitchFitMode(mode: MidiPitchFitMode) {
    if (_uiState.value.midiPitchFitMode == mode) return
    _uiState.update { it.copy(midiPitchFitMode = mode) }
    reprocessImportedMidiFile()
  }

  private fun reprocessImportedMidiFile() {
    val filePath = importedMidiFilePath ?: return
    val displayName = importedMidiDisplayName ?: return
    importFile(filePath, displayName)
  }

  fun setLengthSelectionMode(mode: TranscriptionLengthMode) {
    _uiState.update { it.copy(lengthSelectionMode = mode) }
  }

  fun setPieceLearningMode(enabled: Boolean) {
    val resumeMatching = !enabled && isRecoveringMistake && _uiState.value.isMicrophoneEnabled
    if (!enabled && isRecoveringMistake) cancelMistakeRecovery(resumeMatching = false)
    wrongDetectionStreak = 0
    pieceLearningAwaitingRearticulation = false
    val notes = _uiState.value.songNotes
    val firstPlayable = notes.indexOfFirst { it.note != ShakuhachiNote.REST && it.note != ShakuhachiNote.PHRASE_END }.coerceAtLeast(0)
    _uiState.update {
      it.copy(
        isPieceLearningMode = enabled,
        pieceLearningStartIndex = if (enabled) firstPlayable else it.currentNoteIndex,
      )
    }
    if (resumeMatching) startAudioProcessing()
  }

  fun setPieceLearningStartAtCurrentNote() {
    _uiState.update { state ->
      val selectedIndex =
        firstPieceLearningNoteIndex(state.currentNoteIndex, state.songNotes) ?: state.pieceLearningStartIndex
      pieceLearningAwaitingRearticulation = false
      state.copy(pieceLearningStartIndex = selectedIndex)
    }
  }

  fun toggleMicrophone() {
    if (_uiState.value.isMicrophoneEnabled) {
      stopMicrophone()
    } else {
      startMicrophone()
    }
  }

  fun togglePerformanceTakeControls() {
    val state = _uiState.value
    if (state.isRecordingTake || state.isSavingPerformanceTake || pendingPerformanceTakeStart) return
    _uiState.update { it.copy(showPerformanceTakeControls = !it.showPerformanceTakeControls) }
  }

  fun startPerformanceTake() {
    if (_uiState.value.isRecordingTake || _uiState.value.isSavingPerformanceTake) return
    if (performanceTakeStorage == null) {
      showError("Recording unavailable", "Local performance-take storage is unavailable.")
      return
    }
    if (_uiState.value.isMicrophoneEnabled) {
      beginPerformanceTakeRecording()
    } else {
      pendingPerformanceTakeStart = true
      startMicrophone()
    }
  }

  fun stopPerformanceTake() {
    if (_uiState.value.isRecordingTake) finishPerformanceTakeRecording()
  }

  fun setPerformanceTakeMix(takeMix: Float) {
    val mix = takeMix.coerceIn(0f, 1f)
    _uiState.update { it.copy(performanceTakeMix = mix) }
    tonePlayer?.setTakeMix(mix)
  }

  fun replayPerformanceTake() {
    val state = _uiState.value
    if (state.isPlaying || state.isRecordingTake || state.isSavingPerformanceTake) return
    processingScope.launch {
      val song = _uiState.value.selectedSong ?: return@launch
      val take =
        activePerformanceTake?.takeIf { it.songId == song.id }
          ?: unsavedPerformanceTakes.value[song.id]
          ?: performanceTakeStorage?.let { storage -> withContext(Dispatchers.IO) { storage.load(song.id) } }
      if (take == null) {
        showError("Take unavailable", "No saved recording is available for this song.")
        return@launch
      }
      tonePlayer?.prepare()?.exceptionOrNull()?.let { failure ->
        showError(TONE_OUTPUT_FAILURE_TITLE, toneOutputFailureMessage(failure))
        return@launch
      }
      if (isMicrophonePracticeActive) stopMicrophone()
      audioCapture.setAudioSampleObserver(null)
      audioCapture.stopCapture()
      audioProcessingJob?.cancel()
      tonePlayer?.stopTone()
      activePerformanceTake = take
      val startIndex = take.startNoteIndex.coerceIn(0, (_uiState.value.songNotes.size - 1).coerceAtLeast(0))
      val startProgress = take.startNoteProgress
      currentNoteIndex = startIndex
      takeReplayTempoScale = takeReplayScale(take, song, _uiState.value.bpm)
      isPaused = false
      hasPlayedOnce = false
      isTakeReplayMode = true
      _uiState.update {
        it.copy(
          hasPerformanceTake = true,
          performanceTakeDurationMs = take.durationMs,
          isMicrophoneEnabled = false,
          isListening = false,
          isPlayingTake = true,
          currentNoteIndex = startIndex,
          playbackNoteIndex = startIndex,
          playbackProgress = startProgress,
          loopStartIndex = null,
          loopEndIndex = null,
        )
      }
      tonePlayer?.startTakePlayback(take, _uiState.value.performanceTakeMix)
      playSongByMachine()
    }
  }

  fun deletePerformanceTake() {
    val songId = _uiState.value.selectedSong?.id ?: return
    val storage = performanceTakeStorage ?: return
    if (isTakeReplayMode) stopPlaying()
    processingScope.launch(Dispatchers.IO) {
      try {
        storage.delete(songId)
        unsavedPerformanceTakes.update { it - songId }
        if (activePerformanceTake?.songId == songId) activePerformanceTake = null
        _uiState.update { state ->
          if (state.selectedSong?.id == songId) {
            state.copy(
              hasPerformanceTake = false,
              isPlayingTake = false,
              performanceTakeDurationMs = 0L,
              statusMessage = "Recording deleted",
            )
          } else {
            state
          }
        }
      } catch (error: Exception) {
        showError("Delete failed", error.message ?: "Could not delete the saved recording.")
      }
    }
  }

  private fun beginPerformanceTakeRecording() {
    val song = _uiState.value.selectedSong ?: return
    val state = _uiState.value
    val startIndex = if (state.isPlaying) state.playbackNoteIndex else state.currentNoteIndex
    val startProgress = if (state.isPlaying) state.playbackProgress else 0f
    val recorder =
      runCatching {
        PerformanceTakeRecorder(song.id, 44100, startIndex.coerceAtLeast(0), startProgress)
      }.getOrElse { error ->
        pendingPerformanceTakeStart = false
        showError("Recording failed", error.message ?: "Could not start the recording.")
        return
      }
    performanceTakeRecorder = recorder
    observePerformanceTake(recorder)
    _uiState.update { it.copy(isRecordingTake = true, statusMessage = "Recording locally; maximum length is five minutes") }
    pendingPerformanceTakeStart = false
  }

  private fun observePerformanceTake(recorder: PerformanceTakeRecorder) {
    audioCapture.setAudioSampleObserver { sample ->
      if (!recorder.add(sample.samples)) {
        audioCapture.setAudioSampleObserver(null)
        processingScope.launch { finishPerformanceTakeRecording() }
      }
    }
  }

  private fun finishPerformanceTakeRecording() {
    audioCapture.setAudioSampleObserver(null)
    val recorder = performanceTakeRecorder ?: return
    performanceTakeRecorder = null
    val storage = performanceTakeStorage ?: return
    val songId = _uiState.value.selectedSong?.id
    _uiState.update { it.copy(isRecordingTake = false, isSavingPerformanceTake = true, statusMessage = "Saving local recording") }
    val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    saveScope.launch {
      var take: PerformanceTake? = null
      try {
        val completedTake = recorder.finish()
        if (completedTake == null) {
          _uiState.update { it.copy(isSavingPerformanceTake = false, statusMessage = "No audio was captured") }
          return@launch
        }
        take = completedTake
        activePerformanceTake = completedTake
        unsavedPerformanceTakes.update { it + (completedTake.songId to completedTake) }
        storage.save(completedTake)
        unsavedPerformanceTakes.update { it - completedTake.songId }
        _uiState.update { state ->
          if (state.selectedSong?.id == completedTake.songId) {
            state.copy(
              hasPerformanceTake = true,
              isSavingPerformanceTake = false,
              performanceTakeDurationMs = completedTake.durationMs,
              statusMessage = "Recording saved locally",
            )
          } else {
            state.copy(isSavingPerformanceTake = false)
          }
        }
      } catch (error: Exception) {
        take?.let { unsavedPerformanceTakes.update { takes -> takes + (it.songId to it) } }
        _uiState.update { state ->
          state.copy(
            hasPerformanceTake = if (state.selectedSong?.id == songId) take != null else state.hasPerformanceTake,
            isSavingPerformanceTake = false,
            performanceTakeDurationMs = if (state.selectedSong?.id == songId) take?.durationMs ?: 0L else state.performanceTakeDurationMs,
            errorTitle = "Recording could not be saved",
            errorMessage = error.message ?: "The take remains available in memory until this screen closes.",
          )
        }
      } finally {
        saveScope.cancel()
      }
    }
  }

  private fun takeReplayScale(
    take: PerformanceTake,
    song: ShakuhachiSong,
    bpm: Int,
  ): Float {
    val timedSong = song.withPhraseBreathPauses()
    if (timedSong.notes.isEmpty()) return 1f
    val firstIndex = take.startNoteIndex.coerceIn(0, timedSong.notes.lastIndex)
    var scoreDurationMs = 0.0
    var firstNoteDurationMs = 0.0
    for (index in firstIndex..timedSong.notes.lastIndex) {
      val start = timedSong.noteStartInSixteenths(index)
      val duration = timedSong.noteDurationInSixteenths(index)
      val noteDurationMs =
        timedSong.durationMsAt(
          start,
          duration,
          bpm.toFloat(),
          timedSong.notes[index].measuredDurationMs.takeIf { timedSong.kinkoScoreTiming == null },
        )
      scoreDurationMs += noteDurationMs
      if (index == firstIndex) firstNoteDurationMs = noteDurationMs.toDouble()
      val noteEnd = start + duration
      if (index < timedSong.notes.lastIndex) {
        val nextStart = timedSong.noteStartInSixteenths(index + 1)
        if (nextStart > noteEnd) {
          scoreDurationMs +=
            timedSong.durationMsAt(
              noteEnd,
              nextStart - noteEnd,
              bpm.toFloat(),
            )
        }
      }
    }
    scoreDurationMs -= firstNoteDurationMs * take.startNoteProgress
    return if (scoreDurationMs <= 0.0) 1f else (take.durationMs / scoreDurationMs).toFloat()
  }

  private fun startMicrophone() {
    processingScope.launch {
      if (!audioCapture.hasMicrophonePermission()) {
        pendingPerformanceTakeStart = false
        _uiState.value = _uiState.value.copy(showPermissionDialog = true)
        return@launch
      }
      if (pendingPerformanceTakeStart) beginPerformanceTakeRecording()
      if (audioCapture.startCapture()) {
        val state = _uiState.value
        val start = state.loopStartIndex
        val end = state.loopEndIndex
        val playAlongStart =
          if (state.isPieceLearningMode) {
            firstPieceLearningNoteIndex(
              state.pieceLearningStartIndex,
              state.songNotes,
            ) ?: state.pieceLearningStartIndex.coerceIn(0, (state.songNotes.size - 1).coerceAtLeast(0))
          } else if (start != null && end != null && end >= start) {
            currentNoteIndex.coerceIn(start, end)
          } else {
            currentNoteIndex
          }
        isMicrophonePracticeActive = true
        pieceLearningAwaitingRearticulation = false
        wrongDetectionStreak = 0
        _uiState.value =
          state.copy(
            isMicrophoneEnabled = true,
            isListening = true,
            playAlongNoteIndex = playAlongStart,
            playAlongProgress = 0f,
            isPlayAlongInPause = state.songNotes.getOrNull(playAlongStart)?.note == ShakuhachiNote.REST,
          )
        startAudioProcessing()
      } else {
        pendingPerformanceTakeStart = false
        finishPerformanceTakeRecording()
        _uiState.update { it.copy(isMicrophoneEnabled = false, isListening = false) }
      }
    }
  }

  fun clearPermissionDialog() {
    _uiState.value = _uiState.value.copy(showPermissionDialog = false)
  }

  private fun stopMicrophone() {
    finishPerformanceTakeRecording()
    recoveryJob?.cancel()
    recoveryJob = null
    isRecoveringMistake = false
    tonePlayer?.stopTone()
    isMicrophonePracticeActive = false
    processingScope.launch {
      audioProcessingJob?.cancel()
      audioCapture.stopCapture()
      pieceLearningAwaitingRearticulation = false
      activeNoteDetector.reset()
      lastExpectedFrequency = null
      _uiState.value = _uiState.value.copy(isMicrophoneEnabled = false, isListening = false)
    }
  }

  fun cleanup() {
    stopMidiPreview()
    pendingPerformanceTakeStart = false
    finishPerformanceTakeRecording()
    tonePlayer?.stopTakePlayback()
    recoveryJob?.cancel()
    recoveryJob = null
    if (isMicrophonePracticeActive) stopMicrophone()
    playJob?.cancel()
    playJob = null
    audioProcessingJob?.cancel()
    audioProcessingJob = null
    tonePlayer?.stopTone()
    audioCapture.release()
  }

  private fun setupAudioCaptureMonitoring() {
    processingScope.launch {
      audioCapture.captureState.collect { state ->
        when (state) {
          AudioCapture.CaptureState.IDLE, AudioCapture.CaptureState.STOPPING -> {
            _uiState.update { it.copy(isListening = false) }
          }

          AudioCapture.CaptureState.CAPTURING, AudioCapture.CaptureState.STARTING -> {
            _uiState.update { it.copy(isListening = true) }
          }

          AudioCapture.CaptureState.ERROR -> {
            pendingPerformanceTakeStart = false
            finishPerformanceTakeRecording()
            _uiState.update {
              it.copy(
                isListening = false,
                isMicrophoneEnabled = false,
                showError = true,
                statusMessage = "Audio capture error",
              )
            }
          }
        }
      }
    }
  }

  private fun calculateRmsInternal(samples: FloatArray): Float {
    if (samples.isEmpty()) return 0f
    var sum = 0f
    for (s in samples) sum += s * s
    return sqrt(sum / samples.size)
  }

  private fun cancelMistakeRecovery(resumeMatching: Boolean) {
    recoveryJob?.cancel()
    recoveryJob = null
    isRecoveringMistake = false
    wrongDetectionStreak = 0
    tonePlayer?.stopTone()
    activeNoteDetector.reset()
    lastExpectedFrequency = null
    if (resumeMatching && _uiState.value.isMicrophoneEnabled) startAudioProcessing()
  }

  private fun startMistakeRecovery(targetIndex: Int) {
    if (recoveryJob?.isActive == true) return
    isRecoveringMistake = true
    wrongDetectionStreak = 0
    audioProcessingJob?.cancel()
    recoveryJob =
      processingScope.launch {
        val state = _uiState.value
        val note = state.songNotes.getOrNull(targetIndex) ?: return@launch
        val pitch =
          ShakuhachiPitchDatabase.resolvePitchTarget(
            note,
            state.selectedLength,
            state.customPitchRange.takeIf { state.useCustomRange },
            state.tozanPitchCalibration,
            state.kskPitchCalibration,
            state.notation.presetId == NotationPresetId.KSK,
            state.instrumentPitchCalibration,
            includeKskU = state.notation.noteGlyphSet.supportsU(),
          )
        val durationMs = (60000.0 / state.bpm / 4.0 * note.noteDuration).toLong().coerceAtLeast(1L)
        if (pitch != null && tonePlayer != null) {
          repeat(3) { repeatIndex ->
            tonePlayer.playTone(
              frequency = pitch.frequency,
              durationMs = durationMs,
              volume = 1f,
              attackStrength = note.attackStrength,
              releaseStrength = note.releaseStrength,
              vibrato = note.vibrato,
              tremoloAmplitude = note.tremoloAmplitude,
              pitchBend = note.pitchBend,
              decay = note.decay,
              expression = note.expression,
              brightness = note.brightness,
              aftertouch = note.aftertouch,
              portamento = note.portamento,
              repeatArticulation = repeatIndex > 0,
            )
            delay(durationMs)
          }
        }
        _uiState.update { it.copy(statusMessage = "Repeats complete; restarting from your selected note in 5 seconds") }
        delay((5000 * recoveryWaitScale).toLong())
        activeNoteDetector.reset()
        lastExpectedFrequency = null
        _uiState.update {
          it.copy(
            playAlongNoteIndex = it.pieceLearningStartIndex,
            playAlongProgress = 0f,
            statusMessage = "Restarted from selected note",
          )
        }
        isRecoveringMistake = false
        if (_uiState.value.isMicrophoneEnabled) startAudioProcessing()
      }
  }

  private fun startAudioProcessing() {
    audioProcessingJob?.cancel()
    var lastProcessTime = MonotonicTime.nowMs()
    // Create Goertzel detector with current volume threshold
    val detector = expectedNoteDetectorFactory(volumeThreshold)
    activeNoteDetector = detector
    audioProcessingJob =
      processingScope.launch {
        audioCapture.audioSamples.collect { sample ->
          val now = MonotonicTime.nowMs()
          val dt = now - lastProcessTime
          lastProcessTime = now

          val rms = calculateRmsInternal(sample.samples)
          val state = _uiState.value
          val notes = state.songNotes

          // In Hero mode, we use playAlongNoteIndex for monitoring
          var currentIndex = state.playAlongNoteIndex

          if (currentIndex < 0 || currentIndex >= notes.size) return@collect

          // Skip phrase ends
          while (notes[currentIndex].note == ShakuhachiNote.PHRASE_END && notes[currentIndex].noteDuration == 0) {
            currentIndex++
            if (currentIndex >= notes.size) {
              _uiState.value = state.copy(isListening = false, statusMessage = "Play along finished")
              audioCapture.stopCapture()
              audioProcessingJob?.cancel()
              return@collect
            }
          }

          val currentNote = notes[currentIndex]
          val isRest = currentNote.note == ShakuhachiNote.REST || currentNote.note == ShakuhachiNote.PHRASE_END
          val msPer16th = 60000.0 / state.bpm / 4.0

          if (isRest) {
            lastExpectedFrequency = null
            // Compare with internal threshold (volumeThreshold / 1000f)
            if (rms < volumeThreshold / 1000f) {
              val noteDurationMs = (msPer16th * currentNote.noteDuration).toLong()
              val currentProgressMs = (state.playAlongProgress * noteDurationMs).toLong()
              val newProgressMs = currentProgressMs + dt

              if (newProgressMs >= noteDurationMs) {
                val nextIndex = nextPlayAlongNoteIndex(currentIndex, notes, state.loopStartIndex, state.loopEndIndex)
                detector.reset()
                if (nextIndex != null) {
                  val nextRest =
                    notes[nextIndex].note == ShakuhachiNote.REST ||
                      (notes[nextIndex].note == ShakuhachiNote.PHRASE_END && notes[nextIndex].noteDuration > 0)
                  _uiState.value =
                    state.copy(
                      playAlongNoteIndex = nextIndex,
                      playAlongProgress = 0f,
                      isPlayAlongInPause = nextRest,
                    )
                } else {
                  _uiState.value =
                    state.copy(isListening = false, statusMessage = "Play along finished")
                  audioCapture.stopCapture()
                  audioProcessingJob?.cancel()
                }
              } else {
                _uiState.value =
                  state.copy(
                    playAlongProgress = newProgressMs.toFloat() / noteDurationMs,
                  )
              }
            }
          } else {
            val length = state.selectedLength
            val expectedPitch =
              ShakuhachiPitchDatabase.resolvePitchTarget(
                currentNote,
                length,
                state.customPitchRange.takeIf { state.useCustomRange },
                state.tozanPitchCalibration,
                state.kskPitchCalibration,
                state.notation.presetId == NotationPresetId.KSK,
                state.instrumentPitchCalibration,
                includeKskU = state.notation.noteGlyphSet.supportsU(),
              )

            if (expectedPitch != null) {
              val expectedFrequency = expectedPitch.frequency
              val previousFrequency = lastExpectedFrequency
              if (previousFrequency == null || abs(previousFrequency - expectedFrequency) > 0.01f) {
                detector.reset()
                lastExpectedFrequency = expectedFrequency
              }

              val detection =
                detector.detectExpectedNote(
                  sample.samples,
                  sample.sampleRate,
                  expectedFrequency,
                  pitchMatchPrecision,
                  expectedPitch.acceptedFrequencyRange,
                )

              val detectedFrequency = detection.detectedFrequency
              val distanceFromExpectedCents =
                detectedFrequency?.let { centsDifference(it, expectedFrequency) } ?: Double.POSITIVE_INFINITY
              val isNearMiss = distanceFromExpectedCents <= PIECE_LEARNING_NEAR_MISS_CENTS
              if (state.isPieceLearningMode && !isRecoveringMistake) {
                val articulationReleased =
                  rms < volumeThreshold / 1000f ||
                    (
                      !detection.isExpected &&
                        distanceFromExpectedCents >= PIECE_LEARNING_REARTICULATION_CENTS
                    )
                if (pieceLearningAwaitingRearticulation && articulationReleased) {
                  pieceLearningAwaitingRearticulation = false
                }

                if (
                  detectedFrequency != null &&
                  !detection.isExpected &&
                  detection.confidence > 0.2f &&
                  !isNearMiss &&
                  !pieceLearningAwaitingRearticulation
                ) {
                  wrongDetectionStreak++
                  if (wrongDetectionStreak >= 3) startMistakeRecovery(currentIndex)
                } else {
                  wrongDetectionStreak = 0
                }
              }

              if (detectedFrequency != null) {
                val closestDetected =
                  ShakuhachiPitchDatabase.findClosestPitch(
                    detectedFrequency,
                    state.selectedLength,
                    null,
                    state.customPitchRange.takeIf { state.useCustomRange },
                  )
                val detectedLabel =
                  closestDetected?.let {
                    ShakuhachiNotation(state.notation).getNoteLabel(it.pitch.note)
                  } ?: ShakuhachiNotation(state.notation).getNoteLabel(currentNote.note)

                _uiState.value =
                  _uiState.value.copy(
                    lastDetectedPitch = detectedLabel to detectedFrequency,
                    pitchProximity = detection.proximity,
                  )
              }

              if (
                detection.isExpected &&
                detection.confidence > 0.2f &&
                !(state.isPieceLearningMode && pieceLearningAwaitingRearticulation)
              ) {
                if (state.isPieceLearningMode) {
                  wrongDetectionStreak = 0
                  val nextIndex =
                    nextPieceLearningNoteIndex(
                      currentIndex,
                      notes,
                      state.loopStartIndex,
                      state.loopEndIndex,
                    )
                  detector.reset()
                  lastExpectedFrequency = null
                  if (nextIndex != null) {
                    val nextNote = notes[nextIndex]
                    pieceLearningAwaitingRearticulation =
                      nextNote.note == currentNote.note &&
                      nextNote.register == currentNote.register
                    _uiState.value =
                      _uiState.value.copy(
                        playAlongNoteIndex = nextIndex,
                        playAlongProgress = 0f,
                        isPlayAlongInPause = false,
                      )
                  } else {
                    pieceLearningAwaitingRearticulation = false
                    _uiState.value =
                      _uiState.value.copy(isListening = false, statusMessage = "Piece learning complete")
                    audioCapture.stopCapture()
                    audioProcessingJob?.cancel()
                  }
                } else {
                  val noteDurationMs = (msPer16th * currentNote.noteDuration).toLong()
                  val currentProgressMs = (state.playAlongProgress * noteDurationMs).toLong()
                  val newProgressMs = currentProgressMs + dt

                  if (newProgressMs >= noteDurationMs) {
                    val nextIndex = nextPlayAlongNoteIndex(currentIndex, notes, state.loopStartIndex, state.loopEndIndex)
                    detector.reset()
                    if (nextIndex != null) {
                      val nextRest =
                        notes[nextIndex].note == ShakuhachiNote.REST ||
                          (notes[nextIndex].note == ShakuhachiNote.PHRASE_END && notes[nextIndex].noteDuration > 0)
                      _uiState.value =
                        _uiState.value.copy(
                          playAlongNoteIndex = nextIndex,
                          playAlongProgress = 0f,
                          isPlayAlongInPause = nextRest,
                        )
                    } else {
                      _uiState.value =
                        state.copy(isListening = false, statusMessage = "Play along finished")
                      audioCapture.stopCapture()
                      audioProcessingJob?.cancel()
                    }
                  } else {
                    _uiState.value =
                      _uiState.value.copy(
                        playAlongProgress = newProgressMs.toFloat() / noteDurationMs,
                      )
                  }
                }
              }
            } else if (currentNote.requiresTozanCalibration()) {
              _uiState.value = _uiState.value.copy(statusMessage = "Calibrate this Tozan pitch in Tuner")
            }
          }
        }
      }
  }

  fun setSongStringInput(input: String) {
    val glyphSet = _uiState.value.notation.noteGlyphSet
    val parsed = input.takeIf { it.isNotBlank() }?.let { runCatching { SongNotationParser.parseSongText(it, glyphSet) } }
    _uiState.value =
      _uiState.value.copy(
        songStringInput = input,
        notationPreviewNotes = parsed?.getOrNull()?.notes.orEmpty(),
        notationEditorError = parsed?.exceptionOrNull()?.message,
      )
  }

  private fun openNotationEditor(song: ShakuhachiSong) {
    _uiState.value =
      _uiState.value.copy(
        showSongSelection = false,
        showSongPlayback = false,
        showNotationEditor = true,
        selectedSong = song,
        songStringInput =
          SongNotationParser.toNotationString(
            song.notes,
            song.title,
            _uiState.value.notation.noteGlyphSet,
            metadata = SongNotationMetadata.fromSong(song),
          ),
        notationPreviewNotes = song.notes,
        notationEditorError = null,
      )
  }

  fun closeNotationEditor() {
    val state = _uiState.value
    _uiState.value =
      state.copy(
        showSongSelection = true,
        showSongPlayback = false,
        showNotationEditor = false,
        selectedSong = null,
        notationPreviewNotes = emptyList(),
        notationEditorError = null,
        transcriptionLengthWarning = null,
      )
  }

  fun closeAnnotationWorkspace() {
    _uiState.value = _uiState.value.copy(showAnnotationWorkspace = false, annotationDraftId = null)
  }

  fun useNotationEditorSong() {
    val state = _uiState.value
    val parsed = runCatching { SongNotationParser.parseSongText(state.songStringInput, state.notation.noteGlyphSet) }
    val editedSong =
      parsed.getOrElse {
        _uiState.value = _uiState.value.copy(notationEditorError = it.message ?: "Invalid notation.")
        return
      }
    val sourceSong = _uiState.value.selectedSong
    val notes = restoreMeasuredDurationsIfUnchanged(sourceSong?.notes.orEmpty(), editedSong.notes)
    val updatedSong =
      sourceSong?.let { currentSong ->
        currentSong.copy(
          title = editedSong.title,
          notes = notes,
          kinkoScoreTiming = null,
          japaneseTitle = editedSong.japaneseTitle ?: currentSong.japaneseTitle,
          school = editedSong.school ?: currentSong.school,
          history = editedSong.history ?: currentSong.history,
          catalog = editedSong.catalog ?: currentSong.catalog,
          century = editedSong.century ?: currentSong.century,
          artist = editedSong.artist ?: currentSong.artist,
        )
      } ?: editedSong.copy(notes = notes, kinkoScoreTiming = null)
    selectSong(updatedSong)
  }

  fun importSongString() {
    val state = _uiState.value
    val input = state.songStringInput
    if (input.isBlank()) return

    try {
      selectSong(SongNotationParser.parseSongText(input, state.notation.noteGlyphSet))
    } catch (e: Exception) {
      showError("Parse Error", e.message ?: "Failed to parse song string.")
    }
  }

  fun previewImportedMidiTrack(candidate: MidiTrackCandidate) {
    val previewPlayer = tonePlayer ?: return
    val song = candidate.song
    if (_uiState.value.previewingMidiTrackId == song.id) {
      stopMidiPreview()
      return
    }
    stopMidiPreview()
    _uiState.update { it.copy(previewingMidiTrackId = song.id) }
    midiPreviewJob =
      processingScope.launch {
        var remainingPreviewMs = 6_000L
        try {
          val outputFailure = previewPlayer.prepare().exceptionOrNull()
          if (outputFailure != null) {
            showError(TONE_OUTPUT_FAILURE_TITLE, toneOutputFailureMessage(outputFailure))
            return@launch
          }
          for (index in song.notes.indices) {
            if (remainingPreviewMs <= 0L) break
            currentCoroutineContext().ensureActive()
            val state = _uiState.value
            val note = song.notes[index]
            val durationMs =
              song
                .durationMsAt(
                  song.noteStartInSixteenths(index),
                  song.noteDurationInSixteenths(index),
                  state.bpm.coerceAtLeast(1).toFloat(),
                  note.measuredDurationMs,
                ).coerceAtLeast(1L)
                .coerceAtMost(1_200L)
                .coerceAtMost(remainingPreviewMs)
            if (note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END) {
              val pitch =
                ShakuhachiPitchDatabase.resolvePitchTarget(
                  note,
                  song.recommendedLength ?: state.selectedLength,
                  state.customPitchRange.takeIf { state.useCustomRange },
                  state.tozanPitchCalibration,
                  state.kskPitchCalibration,
                  state.notation.presetId == NotationPresetId.KSK,
                  state.instrumentPitchCalibration,
                  includeKskU = state.notation.noteGlyphSet.supportsU(),
                )
              if (pitch != null) {
                val volume = (note.volume * 0.45f).coerceIn(0f, 0.45f)
                previewPlayer.playTone(
                  frequency = pitch.frequency,
                  durationMs = durationMs,
                  volume = volume,
                  attackStrength = note.attackStrength,
                  releaseStrength = note.releaseStrength,
                  vibrato = note.vibrato,
                  tremoloAmplitude = note.tremoloAmplitude,
                  pitchBend = note.pitchBend,
                  decay = note.decay,
                  expression = note.expression,
                  brightness = note.brightness,
                  aftertouch = note.aftertouch,
                  portamento = note.portamento,
                  repeatArticulation = note.hasRepeatArticulationAfter(song.notes.getOrNull(index - 1)),
                  endVolume = ((note.endVolume ?: note.volume) * 0.45f).coerceIn(0f, 0.45f),
                )
              }
            }
            delay(durationMs)
            if (_uiState.value.previewingMidiTrackId == song.id) previewPlayer.stopTone()
            remainingPreviewMs -= durationMs
          }
        } finally {
          if (_uiState.value.previewingMidiTrackId == song.id) {
            previewPlayer.stopTone()
            _uiState.update { state ->
              if (state.previewingMidiTrackId == song.id) state.copy(previewingMidiTrackId = null) else state
            }
          }
        }
      }
  }

  fun stopMidiPreview() {
    midiPreviewJob?.cancel()
    midiPreviewJob = null
    tonePlayer?.stopTone()
    _uiState.update { state ->
      if (state.previewingMidiTrackId != null) state.copy(previewingMidiTrackId = null) else state
    }
  }

  fun importFile(
    filePath: String,
    displayName: String = filePath,
  ) {
    val extension = displayName.substringAfterLast('.', "").lowercase()
    if (extension == "mid" || extension == "midi") {
      importedMidiFilePath = filePath
      importedMidiDisplayName = displayName
    } else {
      importedMidiFilePath = null
      importedMidiDisplayName = null
    }
    stopMidiPreview()
    fileImportJob?.cancel()
    _uiState.update {
      it.copy(
        importedMidiTracks = emptyList(),
        importedMidiRejections = emptyList(),
        previewingMidiTrackId = null,
        isImportingFile = true,
        importedFileName = displayName,
        errorTitle = null,
        errorMessage = null,
      )
    }
    fileImportJob =
      processingScope.launch {
        try {
          if (extension == "mid" || extension == "midi") {
            val state = _uiState.value
            val importResult =
              songDatabase
                .getMidiShakuConverter()
                .processImportedFile(
                  filePath = filePath,
                  simplificationMode = state.midiNoteSimplificationMode,
                  pitchFitMode = state.midiPitchFitMode,
                  selectedLength = state.selectedLength,
                )
            currentCoroutineContext().ensureActive()
            val failure = importResult.failure
            if (failure != null || importResult.candidates.isEmpty()) {
              _uiState.update {
                it.copy(
                  isImportingFile = false,
                  importedMidiRejections = importResult.rejectedTracks,
                )
              }
              val title =
                when (failure?.kind) {
                  MidiImportFailureKind.INVALID_FILE -> "Invalid MIDI file"
                  MidiImportFailureKind.UNSUPPORTED_FORMAT -> "Unsupported MIDI file"
                  MidiImportFailureKind.NO_SUITABLE_TRACKS -> "No suitable MIDI tracks"
                  null -> "Import Error"
                }
              val message =
                failure?.message?.let { failureMessage -> "$displayName: $failureMessage" }
                  ?: "No suitable melody tracks were found in $displayName."
              showError(title, message)
            } else {
              _uiState.update {
                it.copy(
                  importedMidiTracks = importResult.candidates,
                  importedMidiRejections = importResult.rejectedTracks,
                  isImportingFile = false,
                )
              }
            }
          } else if (extension == "wav" || extension == "mp3") {
            val state = _uiState.value
            val storage = annotationDraftStorage ?: error("Audio review is unavailable on this platform.")
            val source =
              withContext(Dispatchers.IO) {
                storage.copyRecording(filePath, displayName).also { copiedSource ->
                  storage.save(
                    AudioAnnotationDraft(
                      id = copiedSource.id,
                      title = copiedSource.title,
                      audioPath = copiedSource.audioPath,
                      sourceFingerprint = copiedSource.sourceFingerprint,
                      sourceAudioPath = copiedSource.sourceAudioPath,
                      durationMs = 0L,
                      leadingSilenceMs = 0L,
                      generatedSongBpm = 80,
                      length = state.selectedLength,
                      preferredLength = state.selectedLength,
                      lengthSelectionMode = state.lengthSelectionMode,
                      resolvedLength =
                        if (state.lengthSelectionMode == TranscriptionLengthMode.KNOWN_LENGTH) {
                          state.selectedLength
                        } else {
                          null
                        },
                      generatedEvents = emptyList(),
                      reviewedEvents = emptyList(),
                      pitchContour = emptyList(),
                      updatedAtEpochMs = 0L,
                    ),
                  )
                }
              }
            currentCoroutineContext().ensureActive()
            _uiState.update {
              it.copy(
                showAnnotationWorkspace = true,
                annotationDraftId = source.id,
                isImportingFile = false,
              )
            }
          } else {
            _uiState.update { it.copy(isImportingFile = false) }
            showError(
              "Import Error",
              "Unsupported file: $displayName. Choose a MIDI (.mid/.midi), WAV, or MP3 file.",
            )
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          currentCoroutineContext().ensureActive()
          _uiState.update { it.copy(isImportingFile = false) }
          val details = e.message?.takeIf { it.isNotBlank() }
          val message =
            if (details == null) {
              "Could not import $displayName. Check that the file is valid and try again."
            } else {
              "Could not import $displayName. Check that the file is valid and try again. Details: $details"
            }
          showError("Import Error", message)
        }
      }
  }

  fun cancelFileImport() {
    fileImportJob?.cancel()
    fileImportJob = null
    importedMidiFilePath = null
    importedMidiDisplayName = null
    _uiState.update { state ->
      if (state.isImportingFile) state.copy(isImportingFile = false) else state
    }
  }

  private fun showError(
    title: String,
    message: String,
  ) {
    _uiState.value =
      _uiState.value.copy(
        errorTitle = title,
        errorMessage = message,
      )
  }

  fun clearError() {
    _uiState.value =
      _uiState.value.copy(
        errorTitle = null,
        errorMessage = null,
      )
  }

  fun getSongNotationString(): String {
    val state = _uiState.value
    val song = state.selectedSong ?: return ""
    return SongNotationParser.toNotationExportText(song, state.notation.noteGlyphSet)
  }

  fun getSongLosslessText(): String {
    val state = _uiState.value
    val song = state.selectedSong ?: return ""
    return SongNotationParser.toSongText(song, state.notation.noteGlyphSet)
  }

  override fun onCleared() {
    super.onCleared()
    cleanup()
    processingScope.cancel()
  }
}
