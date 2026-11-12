package com.shaku.hero.viewmodel

import androidx.lifecycle.ViewModel
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.AudioFileTranscriber
import com.shaku.hero.audio.ExpectedNoteDetector
import com.shaku.hero.audio.FluteTranscriptionEngine
import com.shaku.hero.audio.GoertzelNoteDetector
import com.shaku.hero.audio.MonotonicTime
import com.shaku.hero.audio.SongToneStyle
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.audio.playNoteWithExpressionCurve
import com.shaku.hero.audio.withPhraseBreathPauses
import com.shaku.hero.data.AppPreferences
import com.shaku.hero.data.AudioFileReader
import com.shaku.hero.data.CustomPitchRange
import com.shaku.hero.data.InstrumentPitchCalibration
import com.shaku.hero.data.KskPitchCalibration
import com.shaku.hero.data.PrintedScoreDraft
import com.shaku.hero.data.PrintedScoreImportService
import com.shaku.hero.data.SavedSongLoadIssue
import com.shaku.hero.data.SavedSongLoadResult
import com.shaku.hero.data.SavedSongStorage
import com.shaku.hero.data.ScoreAudioAligner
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
import com.shaku.hero.data.applyScoreAudioDurations
import com.shaku.hero.data.matchesSearchQuery
import com.shaku.hero.data.newSavedSongId
import com.shaku.hero.data.notation.NotationPreset
import com.shaku.hero.data.notation.NotationPresetId
import com.shaku.hero.data.notation.NotationSettings
import com.shaku.hero.data.notation.NoteLayout
import com.shaku.hero.data.notation.ShakuhachiNotation
import com.shaku.hero.data.notation.supportsU
import com.shaku.hero.data.requiresTozanCalibration
import com.shaku.hero.data.resolvePitchTarget
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import com.shaku.hero.data.shaku.restoreMeasuredDurationsIfUnchanged
import com.shaku.hero.ui.components.HeroSettingsUiState
import com.shaku.hero.ui.components.SongPlaybackUiState
import com.shaku.hero.ui.components.SongSelectionUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * UI State for Challenge Mode
 */
data class ChallengeUiState(
  val showSongSelection: Boolean = true,
  val showSongPlayback: Boolean = false,
  val showNotationEditor: Boolean = false,
  val notationPreviewNotes: List<ShakuhachiNoteWithRegister> = emptyList(),
  val notationEditorError: String? = null,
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
  override val totalNotes: Int = 0,
  override val isPlaying: Boolean = false,
  override val loopStartIndex: Int? = null,
  override val loopEndIndex: Int? = null,
  override val isListening: Boolean = false,
  override val lastDetectedPitch: Pair<String, Float>? = null,
  override val pitchProximity: Float = 0.0f,
  override val selectedLength: ShakuhachiLength = ShakuhachiLength.L_1_8,
  override val customPitchRange: CustomPitchRange? = null,
  val tozanPitchCalibration: TozanPitchCalibration = TozanPitchCalibration(),
  val kskPitchCalibration: KskPitchCalibration = KskPitchCalibration(),
  val instrumentPitchCalibration: InstrumentPitchCalibration = InstrumentPitchCalibration.EMPTY,
  override val useCustomRange: Boolean = false,
  val statusMessage: String = "Ready to play",
  val showPermissionDialog: Boolean = false,
  val showError: Boolean = false,
  override val bpm: Int = 80,
  override val countdownSeconds: Int = 0,
  override val isMicrophoneEnabled: Boolean = false,
  override val filters: DifficultyFilters = DifficultyFilters(),
  override val searchQuery: String = "",
  override val noteCorrectDurationProgress: Map<Int, Float> = emptyMap(),
  val noteAccuracy: Map<Int, Float> = emptyMap(),
  override val selectedTab: SongSelectionTab = SongSelectionTab.LIST,
  override val songStringInput: String = "",
  override val importedMidiTracks: List<ShakuhachiSong> = emptyList(),
  override val isRecognizingScore: Boolean = false,
  override val scoreReviewDraft: PrintedScoreDraft? = null,
  override val isAligningAudio: Boolean = false,
  override val errorTitle: String? = null,
  override val errorMessage: String? = null,
  override val notation: NotationSettings =
    NotationPreset.Kinko
      .toSettings()
      .copy(layout = NoteLayout.DYNAMIC),
  val customNotation: NotationSettings = NotationPreset.Kinko.toSettings(),
  val showTimeSignatures: Boolean = false,
  override val leadInUnits: Int = 16,
  override val showSilentBeatMarkers: Boolean = true,
) : SongSelectionUiState,
  SongPlaybackUiState,
  HeroSettingsUiState {
  override val isDynamic: Boolean = true
  override val playAlongNoteIndex: Int = -1
  override val playAlongProgress: Float = 0f
  override val isPlayAlongInPause: Boolean = false
}

class ChallengeViewModel(
  private val audioCapture: AudioCapture,
  private val expectedNoteDetector: ExpectedNoteDetector,
  private val preferences: AppPreferences,
  private val songDatabase: ShakuhachiSongDatabase,
  private val audioFileReader: AudioFileReader,
  private val savedSongStorage: SavedSongStorage,
  private val songShareService: SongShareService,
  private val printedScoreImportService: PrintedScoreImportService,
  private val tonePlayer: TonePlayer? = null,
) : ViewModel() {
  private val _uiState = MutableStateFlow(ChallengeUiState())
  val uiState: StateFlow<ChallengeUiState> = _uiState.asStateFlow()

  private var audioProcessingJob: Job? = null
  private val processingScope = CoroutineScope(Dispatchers.Default)
  private var pitchMatchPrecision: Float = 0.8f
  private var volumeThreshold: Float = 5.0f
  private var useCustomRangePreference = false
  private var lastExpectedFrequency: Float? = null

  private var currentNoteIndex: Int = 0
  private var isPaused: Boolean = false
  private var hasPlayedOnce: Boolean = false
  private var leadingSilenceWaitInProgress = false
  private var playJob: Job? = null

  init {
    setupAudioCaptureMonitoring()
    processingScope.launch {
      loadSongs()
    }

    processingScope.launch {
      preferences.showSilentBeatMarkers.collectLatest { show ->
        _uiState.value = _uiState.value.copy(showSilentBeatMarkers = show)
      }
    }

    processingScope.launch {
      preferences.notation.collectLatest { notation ->
        _uiState.value =
          _uiState.value.copy(
            notation = notation.copy(layout = NoteLayout.DYNAMIC),
          )
      }
    }

    processingScope.launch {
      preferences.customNotation.collectLatest { customNotation ->
        _uiState.value = _uiState.value.copy(customNotation = customNotation)
      }
    }

    processingScope.launch {
      preferences.shakuhachiLength.collectLatest { length ->
        _uiState.value = _uiState.value.copy(selectedLength = length)
      }
    }

    processingScope.launch {
      preferences.customPitchRange.collectLatest { range ->
        _uiState.value =
          _uiState.value.copy(customPitchRange = range, useCustomRange = useCustomRangePreference && range != null)
      }
    }

    processingScope.launch {
      preferences.useCustomPitchRange.collectLatest { enabled ->
        useCustomRangePreference = enabled
        _uiState.value = _uiState.value.copy(useCustomRange = enabled && _uiState.value.customPitchRange != null)
      }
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

  fun setBpm(newBpm: Int) {
    _uiState.value =
      _uiState.value.copy(
        bpm =
          newBpm.coerceIn(
            FluteTranscriptionEngine.TranscriptionConfig.MIN_BPM,
            FluteTranscriptionEngine.TranscriptionConfig.MAX_BPM,
          ),
      )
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
        notation ?: _uiState.value.customNotation
      preferences.setNotation(targetNotation)
    }
  }

  private suspend fun loadSongs() {
    val songs =
      songDatabase.getAllSongs { file, current, total ->
        _uiState.value = _uiState.value.copy(midiLoadProgress = Triple(file, current, total))
      }
    val savedSongResult =
      runCatching { savedSongStorage.loadWithIssues() }
        .getOrElse {
          showError("Saved Songs Error", it.message ?: "Could not load saved songs.")
          SavedSongLoadResult(emptyList(), emptyList())
        }
    _uiState.value =
      _uiState.value.copy(
        availableSongs = songs,
        savedSongs = savedSongResult.songs,
        savedSongLoadIssues = savedSongResult.issues,
        midiLoadProgress = null,
      )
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
      songShareService.share(song.title, SongNotationParser.toSongText(song, _uiState.value.notation.noteGlyphSet))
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
        val imageId = deletedSong?.sourceScoreImageRef
        if (imageId != null && remainingSongs.none { it.sourceScoreImageRef == imageId }) {
          runCatching { printedScoreImportService.deleteSourceImage(imageId) }
        }
      } catch (e: Exception) {
        showError("Delete Failed", e.message ?: "Could not delete the saved song.")
      }
    }
  }

  fun selectSong(song: ShakuhachiSong) {
    deleteUnsavedScoreImage(_uiState.value.selectedSong, song.sourceScoreImageRef)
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
      leadingSilenceWaitInProgress = false
      tonePlayer?.prepare()
      val songNotes = playableSong.withPhraseBreathPauses().notes
      _uiState.value =
        _uiState.value.copy(
          selectedSong = playableSong,
          showSongSelection = false,
          showSongPlayback = true,
          showNotationEditor = false,
          isPlaying = false,
          songNotes = songNotes,
          currentNoteIndex = 0,
          playbackNoteIndex = -1,
          totalNotes = songNotes.size,
          noteCorrectDurationProgress = emptyMap(),
          noteAccuracy = emptyMap(),
          countdownSeconds = 0,
        )
      currentNoteIndex = 0
      hasPlayedOnce = false
    }
  }

  fun playSongByMachine() {
    val resuming = isPaused
    if (isPaused) {
      isPaused = false
    } else if (!hasPlayedOnce) {
      _uiState.value =
        _uiState.value.copy(
          playbackNoteIndex = if (currentNoteIndex == 0) -1 else currentNoteIndex,
          playbackProgress = 0f,
          isPlaybackInPause =
            currentNoteIndex == 0 &&
              _uiState.value.songNotes
                .getOrNull(0)
                ?.note == ShakuhachiNote.REST,
        )
    } else {
      currentNoteIndex = 0
      _uiState.value =
        _uiState.value.copy(
          playbackNoteIndex = -1,
          playbackProgress = 0f,
          isPlaybackInPause = true,
          noteCorrectDurationProgress = emptyMap(),
          noteAccuracy = emptyMap(),
        )
    }

    hasPlayedOnce = true
    playJob?.cancel()

    playJob =
      processingScope.launch {
        val sourceSong = _uiState.value.selectedSong ?: return@launch
        val song = sourceSong.withPhraseBreathPauses()
        val notes = song.notes
        val noteStartPositions = DoubleArray(notes.size) { index -> song.noteStartInSixteenths(index) }
        val msPer16th = 60000.0 / _uiState.value.bpm / 4.0
        // Countdown for Challenge Mode
        if (_uiState.value.playbackNoteIndex == -1 && !(resuming && leadingSilenceWaitInProgress)) {
          val countdownMs = 5000L
          val leadInUnits = (countdownMs / msPer16th).toInt().coerceAtLeast(1)
          _uiState.value = _uiState.value.copy(leadInUnits = leadInUnits)

          val startTime = MonotonicTime.nowMs()
          while (MonotonicTime.nowMs() - startTime < countdownMs) {
            val elapsed = MonotonicTime.nowMs() - startTime
            val remainingSeconds = 5 - (elapsed / 1000).toInt()
            _uiState.value =
              _uiState.value.copy(
                countdownSeconds = remainingSeconds.coerceAtLeast(1),
                playbackProgress = (elapsed.toFloat() / countdownMs).coerceAtMost(1f),
              )
            delay(16)
          }
          _uiState.value = _uiState.value.copy(countdownSeconds = 0, playbackProgress = 1f)
        }

        _uiState.value = _uiState.value.copy(isPlaying = true)
        startMicrophone()

        val playbackStart = if (_uiState.value.playbackNoteIndex < 0) 0 else _uiState.value.playbackNoteIndex
        val leadingSilenceInSixteenths =
          if (playbackStart == 0 && (!resuming || _uiState.value.playbackNoteIndex < 0)) {
            noteStartPositions.firstOrNull()?.coerceAtLeast(0.0) ?: 0.0
          } else {
            0.0
          }
        val leadingSilenceMs =
          song.durationMsAt(0.0, leadingSilenceInSixteenths, _uiState.value.bpm.toFloat()).coerceAtLeast(0L)
        if (leadingSilenceMs > 0L) {
          leadingSilenceWaitInProgress = true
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
          val leadingSilenceStartTime = MonotonicTime.nowMs()
          val leadingSilenceEndTime = leadingSilenceStartTime + remainingLeadingSilenceMs
          while (MonotonicTime.nowMs() < leadingSilenceEndTime && _uiState.value.isPlaying && _uiState.value.playbackNoteIndex < 0) {
            val elapsedMs = MonotonicTime.nowMs() - leadingSilenceStartTime
            _uiState.value =
              _uiState.value.copy(
                playbackProgress = (leadingSilenceProgress + elapsedMs.toFloat() / leadingSilenceMs).coerceAtMost(1f),
              )
            delay(16)
          }
          if (_uiState.value.isPlaying && _uiState.value.playbackNoteIndex < 0) {
            _uiState.value =
              _uiState.value.copy(playbackNoteIndex = 0, isPlaybackInPause = false, playbackProgress = 0f)
            leadingSilenceWaitInProgress = false
          }
        }
        if (!_uiState.value.isPlaying) return@launch
        for (noteIndex in (if (_uiState.value.playbackNoteIndex < 0) 0 else _uiState.value.playbackNoteIndex) until notes.size) {
          val noteWithRegister = notes[noteIndex]
          val isPhraseEnd = noteWithRegister.note == ShakuhachiNote.PHRASE_END
          if (isPhraseEnd && noteWithRegister.noteDuration == 0) {
            _uiState.value = _uiState.value.copy(playbackNoteIndex = noteIndex, playbackProgress = 1f)
            continue
          }
          val isRest = noteWithRegister.note == ShakuhachiNote.REST || isPhraseEnd

          val startNoteProgress =
            if (noteIndex == _uiState.value.playbackNoteIndex) {
              _uiState.value.playbackProgress
            } else {
              0f
            }

          currentNoteIndex = noteIndex

          val fullNoteDurationInSixteenths = song.noteDurationInSixteenths(noteIndex)
          val audibleNoteDurationInSixteenths = song.audibleNoteDurationInSixteenths(noteIndex)
          val noteDurationMs =
            song
              .durationMsAt(
                noteStartPositions[noteIndex],
                song.noteDurationInSixteenths(noteIndex),
                _uiState.value.bpm.toFloat(),
                noteWithRegister.measuredDurationMs.takeIf { song.kinkoScoreTiming == null },
              ).coerceAtLeast(1L)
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
                      noteWithRegister.copy(
                        noteDuration = song.noteDurationInSixteenths(noteIndex).toInt(),
                        measuredDurationMs = noteWithRegister.measuredDurationMs.takeIf { song.kinkoScoreTiming == null },
                      ),
                    song = song,
                    noteStartInSixteenths = noteStartPositions[noteIndex],
                    bpm = _uiState.value.bpm,
                    durationMs = toneDurationMs,
                    startProgress = toneStartProgress,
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
          val playbackEndTime = playbackStartTime + remainingMs
          _uiState.value =
            _uiState.value.copy(
              currentNoteIndex = noteIndex,
              playbackNoteIndex = noteIndex,
              isPlaybackInPause = isRest,
              playbackProgress = startNoteProgress,
            )

          while (MonotonicTime.nowMs() < playbackEndTime && _uiState.value.isPlaying) {
            if (_uiState.value.playbackNoteIndex != noteIndex) {
              break
            }
            val now = MonotonicTime.nowMs()
            val progress =
              if (now < playbackStartTime) {
                startNoteProgress
              } else {
                (startNoteProgress + (now - playbackStartTime).toFloat() / noteDurationMs).coerceAtMost(1f)
              }
            _uiState.value = _uiState.value.copy(playbackProgress = progress)
            delay(16)
          }
          toneJob?.cancel()
          if (noteWithRegister.note != ShakuhachiNote.PHRASE_END) {
            val state = _uiState.value
            _uiState.value =
              state.copy(
                noteAccuracy =
                  state.noteAccuracy +
                    (noteIndex to (state.noteCorrectDurationProgress[noteIndex] ?: 0f)),
              )
          }
          if (!isRest) {
            tonePlayer?.stopTone()
          }
          val nextNoteStart = noteStartPositions.getOrNull(noteIndex + 1)
          val noteEnd = noteStartPositions[noteIndex] + song.noteDurationInSixteenths(noteIndex)
          if (nextNoteStart != null && nextNoteStart > noteEnd) {
            val gapDurationMs = song.durationMsAt(noteEnd, nextNoteStart - noteEnd, _uiState.value.bpm.toFloat())
            delay(gapDurationMs)
          }
        }

        stopMicrophone()
        _uiState.value = _uiState.value.copy(isPlaying = false, statusMessage = "Playback finished")
      }
  }

  fun stopPlaying() {
    processingScope.launch {
      playJob?.cancel()
      playJob = null
      audioProcessingJob?.cancel()
      audioProcessingJob = null
      isPaused = false
      leadingSilenceWaitInProgress = false
      audioCapture.stopCapture()
      expectedNoteDetector.reset()
      lastExpectedFrequency = null

      _uiState.value =
        _uiState.value.copy(
          isPlaying = false,
          isListening = false,
          isMicrophoneEnabled = false,
          currentNoteIndex = 0,
          playbackNoteIndex = -1,
          playbackProgress = 0f,
          lastDetectedPitch = null,
          pitchProximity = 0.0f,
          countdownSeconds = 0,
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
        countdownSeconds = 0,
      )
  }

  fun pausePlaying() {
    processingScope.launch {
      playJob?.cancel()
      isPaused = true
      _uiState.value = _uiState.value.copy(isPlaying = false, countdownSeconds = 0)
      tonePlayer?.stopTone()
      stopMicrophone()
    }
  }

  fun onNoteClicked(index: Int) {
    processingScope.launch {
      if (_uiState.value.isPlaying) {
        pausePlaying()
      }

      val note = _uiState.value.songNotes.getOrNull(index) ?: return@launch
      val isRest = note.note == ShakuhachiNote.REST || note.note == ShakuhachiNote.PHRASE_END

      currentNoteIndex = index
      _uiState.value =
        _uiState.value.copy(
          currentNoteIndex = index,
          playbackNoteIndex = index,
          playbackProgress = 0f,
          isPlaybackInPause = isRest,
        )

      if (!isRest) {
        val length = _uiState.value.selectedLength
        val state = _uiState.value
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
            repeatArticulation = note.hasRepeatArticulationAfter(_uiState.value.songNotes.getOrNull(index - 1)),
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
        val matchesFilters = !shouldFilterSong(song.notes, currentFilters)
        matchesFilters && song.matchesSearchQuery(query)
      }
    _uiState.value = _uiState.value.copy(availableSongs = filteredSongs)
  }

  private fun shouldFilterSong(
    notes: List<ShakuhachiNoteWithRegister>,
    filters: DifficultyFilters,
  ): Boolean =
    notes.any { note ->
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
    processingScope.launch {
      preferences.setShakuhachiLength(length)
    }
  }

  fun toggleMicrophone() {
    if (_uiState.value.isMicrophoneEnabled) {
      stopMicrophone()
    } else {
      startMicrophone()
    }
  }

  private fun startMicrophone() {
    processingScope.launch {
      if (!audioCapture.hasMicrophonePermission()) {
        _uiState.value = _uiState.value.copy(showPermissionDialog = true)
        return@launch
      }
      if (audioCapture.startCapture()) {
        _uiState.value =
          _uiState.value.copy(
            isMicrophoneEnabled = true,
            isListening = true,
          )
        startAudioProcessing()
      }
    }
  }

  fun clearPermissionDialog() {
    _uiState.value = _uiState.value.copy(showPermissionDialog = false)
  }

  private fun stopMicrophone() {
    processingScope.launch {
      audioProcessingJob?.cancel()
      audioCapture.stopCapture()
      expectedNoteDetector.reset()
      lastExpectedFrequency = null
      _uiState.value = _uiState.value.copy(isMicrophoneEnabled = false, isListening = false)
    }
  }

  fun cleanup() {
    stopPlaying()
    playJob?.cancel()
    audioProcessingJob?.cancel()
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
    var lastProcessTime = MonotonicTime.nowMs()
    var lastNoteIndex = Int.MIN_VALUE
    var noteElapsedMs = 0f
    // Create Goertzel detector with current volume threshold
    val detector = GoertzelNoteDetector(volumeThreshold = volumeThreshold, useYinGuard = true)
    audioProcessingJob =
      processingScope.launch {
        audioCapture.audioSamples.collect { sample ->
          val now = MonotonicTime.nowMs()
          val dt = now - lastProcessTime
          lastProcessTime = now

          val rms = calculateRmsInternal(sample.samples)

          val state = _uiState.value
          val notes = state.songNotes
          val currentIndex = state.playbackNoteIndex

          if (currentIndex != lastNoteIndex) {
            noteElapsedMs = 0f
            lastNoteIndex = currentIndex
          }

          if (currentIndex < -1 || currentIndex >= notes.size) return@collect

          val currentNote = if (currentIndex >= 0) notes[currentIndex] else null
          val isRest = currentNote?.note == ShakuhachiNote.REST
          val msPer16th = 60000.0 / state.bpm / 4.0

          if (currentIndex == -1 && state.isPlaybackInPause) {
            lastExpectedFrequency = null
            return@collect
          }
          if (currentIndex == -1 || isRest) {
            lastExpectedFrequency = null
            // Compare with internal threshold (volumeThreshold / 1000f)
            if (rms < volumeThreshold / 1000f) {
              val pauseDurationUnits =
                if (currentIndex == -1) state.leadInUnits else currentNote?.noteDuration ?: 0
              val pauseDurationMs = (msPer16th * pauseDurationUnits).toFloat()

              if (pauseDurationMs > 0) {
                val currentCorrectMs =
                  (state.noteCorrectDurationProgress[currentIndex] ?: 0f) * pauseDurationMs
                val nextCorrectMs = currentCorrectMs + dt
                val nextProgress = (nextCorrectMs / pauseDurationMs).coerceAtMost(1f)

                _uiState.value =
                  state.copy(noteCorrectDurationProgress = state.noteCorrectDurationProgress + (currentIndex to nextProgress))
              }
            }
          } else if (currentNote != null) {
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

              val noteDurationMs = (msPer16th * currentNote.noteDuration).toFloat()
              noteElapsedMs = (noteElapsedMs + dt).coerceAtMost(noteDurationMs)

              val detection =
                detector.detectExpectedNote(
                  sample.samples,
                  sample.sampleRate,
                  expectedFrequency,
                  pitchMatchPrecision,
                  expectedPitch.acceptedFrequencyRange,
                )

              val detectedFrequency = detection.detectedFrequency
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

              val currentProgress = state.noteCorrectDurationProgress[currentIndex] ?: 0f
              var nextProgress = currentProgress

              if (detection.isExpected && detection.confidence > 0.2f) {
                val currentCorrectMs = currentProgress * noteDurationMs
                val nextCorrectMs = currentCorrectMs + dt
                nextProgress = (nextCorrectMs / noteDurationMs).coerceAtMost(1f)
              }

              val remainingMs = (noteDurationMs - noteElapsedMs)
              if (nextProgress > 0f && remainingMs <= 100f) {
                nextProgress = 1f
              }

              if (nextProgress != currentProgress) {
                _uiState.value =
                  state.copy(
                    noteCorrectDurationProgress =
                      state.noteCorrectDurationProgress + (currentIndex to nextProgress),
                  )
              }
            } else if (currentNote.requiresTozanCalibration()) {
              _uiState.value = _uiState.value.copy(statusMessage = "Calibrate this Tozan pitch in Tuner")
            }
          }
        }
      }
  }

  fun setSongSelectionTab(tab: SongSelectionTab) {
    _uiState.value = _uiState.value.copy(selectedTab = tab)
  }

  fun setSongStringInput(input: String) {
    val glyphSet = _uiState.value.notation.noteGlyphSet
    val parsed = input.takeIf { it.isNotBlank() }?.let { runCatching { SongNotationParser.parseSongText(it, glyphSet) } }
    _uiState.value =
      _uiState.value.copy(
        songStringInput = input,
        notationPreviewNotes = parsed?.getOrNull()?.notes.orEmpty(),
        notationEditorError = parsed?.exceptionOrNull()?.message,
        scoreReviewDraft = _uiState.value.scoreReviewDraft?.copy(audioNotes = emptyList(), audioAlignment = emptyList()),
      )
  }

  private fun openNotationEditor(
    song: ShakuhachiSong,
    scoreReviewDraft: PrintedScoreDraft? = null,
  ) {
    deleteUnsavedScoreImage(_uiState.value.selectedSong, song.sourceScoreImageRef)
    _uiState.value =
      _uiState.value.copy(
        showSongSelection = false,
        showSongPlayback = false,
        showNotationEditor = true,
        selectedSong = song,
        scoreReviewDraft = scoreReviewDraft,
        isAligningAudio = false,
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

  private fun deleteUnsavedScoreImage(
    song: ShakuhachiSong?,
    retainedImageId: String? = null,
  ) {
    val imageId = song?.sourceScoreImageRef ?: return
    if (imageId != retainedImageId && _uiState.value.savedSongs.none { it.sourceScoreImageRef == imageId }) {
      runCatching { printedScoreImportService.deleteSourceImage(imageId) }
    }
  }

  fun closeNotationEditor() {
    val state = _uiState.value
    deleteUnsavedScoreImage(state.selectedSong)
    _uiState.value =
      state.copy(
        showSongSelection = true,
        showSongPlayback = false,
        showNotationEditor = false,
        selectedSong = null,
        scoreReviewDraft = null,
        isAligningAudio = false,
        notationPreviewNotes = emptyList(),
        notationEditorError = null,
      )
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
    val scoreDraft = state.scoreReviewDraft
    val alignment = scoreDraft?.audioAlignment?.filter { event -> event.scoreIndex in editedSong.notes.indices }.orEmpty()
    val notes =
      applyScoreAudioDurations(
        restoreMeasuredDurationsIfUnchanged(sourceSong?.notes.orEmpty(), editedSong.notes),
        scoreDraft?.audioNotes.orEmpty(),
        alignment,
      )
    val updatedSong =
      sourceSong?.let { currentSong ->
        currentSong.copy(
          title = editedSong.title,
          notes = notes,
          kinkoScoreTiming = null,
          scoreAudioAlignment = alignment,
          japaneseTitle = editedSong.japaneseTitle ?: currentSong.japaneseTitle,
          school = editedSong.school ?: currentSong.school,
          history = editedSong.history ?: currentSong.history,
          catalog = editedSong.catalog ?: currentSong.catalog,
          century = editedSong.century ?: currentSong.century,
          artist = editedSong.artist ?: currentSong.artist,
        )
      } ?: editedSong.copy(notes = notes, kinkoScoreTiming = null, scoreAudioAlignment = alignment)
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

  fun importScoreImage(
    imageBytes: ByteArray,
    displayName: String,
  ) {
    _uiState.update { it.copy(isRecognizingScore = true, errorTitle = null, errorMessage = null) }
    processingScope.launch {
      try {
        val result = printedScoreImportService.import(imageBytes, displayName)
        _uiState.update { it.copy(isRecognizingScore = false) }
        openNotationEditor(result.song, result.draft)
      } catch (e: Exception) {
        _uiState.update { it.copy(isRecognizingScore = false) }
        showError("Score Import Error", e.message ?: "Could not recognize this score image.")
      }
    }
  }

  fun alignScoreWithAudio(
    filePath: String,
    displayName: String,
  ) {
    val extension = displayName.substringAfterLast('.', "").lowercase()
    if (extension != "wav" && extension != "mp3") {
      _uiState.update { it.copy(notationEditorError = "Choose a WAV or MP3 recording to align.") }
      return
    }
    _uiState.update { it.copy(isAligningAudio = true, notationEditorError = null) }
    processingScope.launch {
      try {
        val transcription = AudioFileTranscriber(audioFileReader).transcribe(filePath, _uiState.value.selectedLength)
        val alignment = ScoreAudioAligner.align(_uiState.value.notationPreviewNotes, transcription.notes)
        _uiState.update { state ->
          state.copy(
            isAligningAudio = false,
            scoreReviewDraft =
              state.scoreReviewDraft?.copy(
                audioNotes = transcription.notes,
                audioAlignment = alignment,
              ),
          )
        }
      } catch (e: Exception) {
        _uiState.update {
          it.copy(isAligningAudio = false, notationEditorError = e.message ?: "Could not align the recording.")
        }
      }
    }
  }

  fun setScoreAudioMatch(
    scoreIndex: Int,
    audioIndex: Int?,
  ) {
    val draft = _uiState.value.scoreReviewDraft ?: return
    if (audioIndex != null && audioIndex !in draft.audioNotes.indices) return
    val updatedAlignment =
      draft.audioAlignment.map { event ->
        if (event.scoreIndex == scoreIndex) {
          event.copy(audioIndex = audioIndex, confidence = if (audioIndex == null) 0f else 1f, manuallyCorrected = true)
        } else {
          event
        }
      }
    _uiState.update { it.copy(scoreReviewDraft = draft.copy(audioAlignment = updatedAlignment)) }
  }

  fun importFile(
    filePath: String,
    displayName: String = filePath,
  ) {
    processingScope.launch {
      try {
        val extension = displayName.substringAfterLast('.', "").lowercase()
        if (extension == "mid" || extension == "midi") {
          val tracks = songDatabase.getMidiShakuConverter().processFile(filePath)
          if (tracks.isEmpty()) {
            showError("Import Error", "No tracks could be imported from the MIDI file.")
          } else {
            _uiState.value = _uiState.value.copy(importedMidiTracks = tracks)
          }
        } else if (extension == "wav" || extension == "mp3") {
          val transcription = AudioFileTranscriber(audioFileReader).transcribe(filePath, _uiState.value.selectedLength)
          _uiState.update { state -> state.copy(selectedLength = transcription.length) }
          val song =
            ShakuhachiSong(
              id = "transcribed_${System.currentTimeMillis()}",
              title = "Transcribed Audio",
              notes = transcription.notes,
              initialTempoBpm = transcription.bpm.toFloat(),
            )
          openNotationEditor(song)
        } else {
          showError("Import Error", "Unsupported file format.")
        }
      } catch (e: Exception) {
        showError("Import Error", e.message ?: "Failed to import file.")
      }
    }
  }

  private fun showError(
    title: String,
    message: String,
  ) {
    _uiState.value = _uiState.value.copy(errorTitle = title, errorMessage = message)
  }

  fun clearError() {
    _uiState.value = _uiState.value.copy(errorTitle = null, errorMessage = null)
  }

  fun getSongNotationString(): String {
    val state = _uiState.value
    val song = state.selectedSong ?: return ""
    return SongNotationParser.toSongText(song, state.notation.noteGlyphSet)
  }

  private fun calculateRmsInternal(samples: FloatArray): Float {
    if (samples.isEmpty()) return 0f
    var sum = 0f
    for (s in samples) sum += s * s
    return sqrt(sum / samples.size)
  }

  override fun onCleared() {
    super.onCleared()
    cleanup()
    processingScope.cancel()
  }
}
