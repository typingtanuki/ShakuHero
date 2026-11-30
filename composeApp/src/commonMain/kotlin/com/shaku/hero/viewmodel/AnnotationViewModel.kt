package com.shaku.hero.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shaku.hero.audio.AcousticPitchEstimate
import com.shaku.hero.audio.AnnotationAudioPlayer
import com.shaku.hero.audio.AudioFileTranscriber
import com.shaku.hero.audio.AudioImportPreprocessingReport
import com.shaku.hero.audio.AudioImportPreprocessor
import com.shaku.hero.audio.AudioPreparationProfile
import com.shaku.hero.audio.AudioResampler
import com.shaku.hero.audio.FluteTranscriptionEngine
import com.shaku.hero.audio.MonotonicTime
import com.shaku.hero.audio.PitchContourPoint
import com.shaku.hero.audio.SampleClockTonePlayer
import com.shaku.hero.audio.SampleClockTransport
import com.shaku.hero.audio.SpectrogramAnalyzer
import com.shaku.hero.audio.SpectrogramData
import com.shaku.hero.audio.TempoDetector
import com.shaku.hero.audio.TonePlaybackEvent
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.audio.TranscriptionLengthMode
import com.shaku.hero.audio.scheduleToneSamples
import com.shaku.hero.audio.toneOutputFailureMessage
import com.shaku.hero.data.AnnotationDraftEvent
import com.shaku.hero.data.AnnotationDraftStorage
import com.shaku.hero.data.AnnotationReviewDecision
import com.shaku.hero.data.AudioAnnotationDraft
import com.shaku.hero.data.AudioChannelSelection
import com.shaku.hero.data.AudioFileReader
import com.shaku.hero.data.AudioSampleAccumulator
import com.shaku.hero.data.AudioStreamInfo
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiPitchWithRegister
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.ShakuhachiSongDatabase
import com.shaku.hero.data.SongSource
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.roundToLong

data class AnnotationNoteEvent(
  val startMs: Long,
  val endMs: Long,
  val note: ShakuhachiNoteWithRegister?,
  val acousticPitchEstimate: AcousticPitchEstimate? = null,
  val reviewDecision: AnnotationReviewDecision? = null,
)

enum class AnnotationPlaybackMode(
  val includesAudio: Boolean,
  val includesTone: Boolean,
  val includesHumanNotation: Boolean = false,
) {
  AUDIO(true, false),
  GENERATED(false, true),
  HUMAN(false, true, true),
  AUDIO_GENERATED(true, true),
  AUDIO_HUMAN(true, true, true),
}

enum class AnnotationPlaybackSpeed(
  val factor: Float,
) {
  HALF(0.5f),
  THREE_QUARTERS(0.75f),
  NORMAL(1f),
  ONE_AND_A_QUARTER(1.25f),
  ONE_AND_A_HALF(1.5f),
}

enum class AnnotationAnalysisStage {
  DECODING,
  PREPROCESSING,
  TRANSCRIBING,
  BUILDING_TIMELINE,
}

enum class AnnotationSpectrogramSource {
  ORIGINAL,
  CONDITIONED,
}

data class AnnotationUiState(
  val songs: List<ShakuhachiSong>,
  val selectedSong: ShakuhachiSong?,
  val durationMs: Long = 0L,
  val playbackPositionMs: Long = 0L,
  val isPlaying: Boolean = false,
  val isLoopingSpan: Boolean = false,
  val isTranscriptionPreparing: Boolean = false,
  val pendingShakuhachiLength: ShakuhachiLength? = null,
  val isPreparing: Boolean = false,
  val isSpectrogramPreparing: Boolean = false,
  val analysisStage: AnnotationAnalysisStage? = null,
  val isAudioAvailable: Boolean = false,
  val playbackMode: AnnotationPlaybackMode = AnnotationPlaybackMode.AUDIO,
  val playbackSpeed: AnnotationPlaybackSpeed = AnnotationPlaybackSpeed.NORMAL,
  val notes: List<AnnotationNoteEvent> = emptyList(),
  val humanReferenceEvents: List<AnnotationNoteEvent> = emptyList(),
  val selectedEventIndex: Int? = null,
  val canUndo: Boolean = false,
  val canRedo: Boolean = false,
  val pitchContour: List<PitchContourPoint> = emptyList(),
  val spectrogram: SpectrogramData? = null,
  val spectrogramSource: AnnotationSpectrogramSource = AnnotationSpectrogramSource.CONDITIONED,
  val audioPreparationReport: AudioImportPreprocessingReport? = null,
  val audioChannelSelection: AudioChannelSelection = AudioChannelSelection.MIX,
  val audioChannelCount: Int = 1,
  val canChangeAudioChannel: Boolean = false,
  val spectrogramGenerationProgress: Float = 0f,
  val soundModelSpectrograms: List<SpectrogramData>? = null,
  val isSoundModelPreparing: Boolean = false,
  val soundModelGenerationProgress: Float = 0f,
  internal val soundModelRenderGeneration: Long = 0L,
  val soundModelError: String? = null,
  val shakuhachiLength: ShakuhachiLength = ShakuhachiLength.L_1_8,
  val lengthSelectionMode: TranscriptionLengthMode = TranscriptionLengthMode.AUTOMATIC,
  val lengthCandidates: List<ShakuhachiLength> = emptyList(),
  val lengthIsAmbiguous: Boolean = false,
  val sourceAudioBpm: Int? = null,
  val sourceTempoConfidence: Float? = null,
  val generatedSongBpm: Int = ANNOTATION_BPM,
  val isLocalAudioDraft: Boolean = false,
  val draftSourceFingerprint: String? = null,
  val hasDraftDurationMismatch: Boolean = false,
  val status: String? = null,
)

internal fun MutableStateFlow<AnnotationUiState>.publishSoundModelProgress(
  generation: Long,
  progress: Float,
) {
  val boundedProgress = progress.coerceIn(0f, 1f)
  update { state ->
    if (state.soundModelRenderGeneration != generation) {
      state
    } else {
      state.copy(soundModelGenerationProgress = boundedProgress)
    }
  }
}

private val annotationRecordingNamesBySongId =
  mapOf(
    "lament-of-the-storm" to "GOT-Lament-of-the-Storm",
    "shadows-in-the-fog" to "GOT-Shadows-In-The-Fog",
    "sun-warm-embrace" to "GOT-The-Suns-Warm-Embrace",
  )

internal fun annotationSongsFor(availableSongs: List<ShakuhachiSong>): List<ShakuhachiSong> =
  availableSongs.filter { song -> song.id in annotationRecordingNamesBySongId }

internal const val ANNOTATION_BPM = 80
internal const val ANNOTATION_MIN_BPM = FluteTranscriptionEngine.TranscriptionConfig.MIN_BPM
internal const val ANNOTATION_MAX_BPM = FluteTranscriptionEngine.TranscriptionConfig.MAX_BPM
internal const val ANNOTATION_TIMELINE_ROW_DURATION_MS = 12_000L

class AnnotationViewModel(
  songDatabase: ShakuhachiSongDatabase,
  private val audioPlayer: AnnotationAudioPlayer,
  private val audioFileReader: AudioFileReader,
  private val tonePlayer: TonePlayer,
  private val draftStorage: AnnotationDraftStorage,
) : ViewModel() {
  private val annotationSongs = annotationSongsFor(songDatabase.getAllSongs())
  private val _uiState = MutableStateFlow(AnnotationUiState(annotationSongs, selectedSong = null))
  val uiState: StateFlow<AnnotationUiState> = _uiState.asStateFlow()

  private var analysisJob: Job? = null
  private var positionJob: Job? = null
  private var tonePreparationJob: Job? = null
  private var soundModelJob: Job? = null
  private var spectrogramJob: Job? = null
  private var loadGeneration = 0L
  private var soundModelGeneration = 0L
  private var soundModelRenderCache: AnnotationSoundModelRenderer.RenderCache? = null
  private var spectrogramGeneration = 0L
  private var playerReady = false
  private var playerRequestActive = false
  private var analysisReady = false
  private var playerFailed = false
  private var playerFailureMessage: String? = null
  private var currentToneEvent = -1
  private var scheduledToneEvents: List<AnnotationNoteEvent> = emptyList()
  private var scheduledToneEventIndex = 0
  private var scheduledToneGeneration = 0L
  private var playerRequestGeneration = 0L
  private var playbackStartPositionMs = 0L
  private var playbackStartTimeMs = 0L
  private val sampleClockTonePlayer = (tonePlayer as? SampleClockTonePlayer)?.takeIf { player -> player.sampleRateHz > 0 }
  private val sampleClockTransport =
    sampleClockTonePlayer?.let { player -> SampleClockTransport(player.sampleRateHz) }
  private var selectedPitchTable: List<ShakuhachiPitchWithRegister> = emptyList()
  private var lengthTranscriptionJob: Job? = null
  private var lengthTranscriptionGeneration = 0L
  private var manuallySelectedLength: ShakuhachiLength? = null
  private var loadedAudio: LoadedAnnotationAudio? = null
  private var activeDraft: AudioAnnotationDraft? = null
  private var draftSaveJob: Job? = null
  private val draftSaveMutex = Mutex()
  private val undoHistory = mutableListOf<TimelineSnapshot>()
  private val redoHistory = mutableListOf<TimelineSnapshot>()
  private val bundledLengthReviews = mutableMapOf<Pair<String, ShakuhachiLength>, BundledLengthReview>()
  private var playbackSpan: PlaybackSpan? = null

  internal fun savedDrafts(): List<AudioAnnotationDraft> = draftStorage.loadAll()

  fun openImportedDraft(draftId: String) {
    if (activeDraft?.id == draftId && _uiState.value.selectedSong?.id == draftId) return
    val draft = draftStorage.load(draftId)
    if (draft == null) {
      _uiState.value = _uiState.value.copy(status = "Could not find this local audio draft.")
      return
    }
    activeDraft = draft
    manuallySelectedLength = null
    val song = ShakuhachiSong(id = draft.id, title = draft.title, notes = emptyList())
    stopPlayback()
    audioPlayer.stop()
    loadSong(song, draft)
  }

  fun selectSong(song: ShakuhachiSong) {
    if (song !in annotationSongs || song == _uiState.value.selectedSong) return
    stopPlayback()
    audioPlayer.stop()
    loadSong(song)
  }

  fun setShakuhachiLength(length: ShakuhachiLength) {
    val state = _uiState.value
    if (state.isSpectrogramPreparing) return
    if (state.hasDraftDurationMismatch) return
    if (state.pendingShakuhachiLength == null && state.shakuhachiLength == length) {
      manuallySelectedLength = length
      return
    }

    val generation = ++lengthTranscriptionGeneration
    lengthTranscriptionJob?.cancel()
    lengthTranscriptionJob = null
    if (state.shakuhachiLength == length) {
      manuallySelectedLength = length
      currentToneEvent = -1
      _uiState.value =
        state.copy(
          isTranscriptionPreparing = false,
          pendingShakuhachiLength = null,
        )
      if (state.isPlaying && state.playbackMode.includesTone) scheduleToneTimeline(state.playbackPositionMs)
      return
    }
    val draft = activeDraft
    if (draft != null && draft.generatedEvents != draft.reviewedEvents) {
      _uiState.value =
        state.copy(status = "Reimport the source to change flute length without replacing reviewed edits.")
      return
    }

    val audio = loadedAudio
    if (audio == null) {
      if (draft != null) {
        _uiState.value = state.copy(status = "Reopen or reimport this audio draft before changing its length.")
        return
      }
      manuallySelectedLength = length
      selectedPitchTable = ShakuhachiPitchDatabase.getPitchesWithRegister(length)
      _uiState.value = state.copy(shakuhachiLength = length)
      return
    }
    val bundledSongId = state.selectedSong?.id?.takeIf { draft == null }
    if (bundledSongId != null) {
      bundledLengthReviews[bundledSongId to state.shakuhachiLength] =
        BundledLengthReview(
          notes = state.notes.toList(),
          selectedEventIndex = state.selectedEventIndex?.takeIf { index -> index in state.notes.indices },
          pitchContour = state.pitchContour.toList(),
          sourceAudioBpm = state.sourceAudioBpm,
          sourceTempoConfidence = state.sourceTempoConfidence,
        )
      val cachedReview = bundledLengthReviews[bundledSongId to length]
      if (cachedReview != null) {
        currentToneEvent = -1
        tonePlayer.stopTone()
        selectedPitchTable = ShakuhachiPitchDatabase.getPitchesWithRegister(length)
        manuallySelectedLength = length
        undoHistory.clear()
        redoHistory.clear()
        val restoredState =
          state.copy(
            notes = cachedReview.notes,
            selectedEventIndex = cachedReview.selectedEventIndex,
            canUndo = false,
            canRedo = false,
            pitchContour = cachedReview.pitchContour,
            sourceAudioBpm = cachedReview.sourceAudioBpm,
            sourceTempoConfidence = cachedReview.sourceTempoConfidence,
            shakuhachiLength = length,
            isTranscriptionPreparing = false,
            pendingShakuhachiLength = null,
            status = "Restored your saved ${length.value}-shaku timeline.",
          )
        _uiState.value = restoredState
        regenerateSoundModelSpectrogram()
        if (restoredState.isPlaying && restoredState.playbackMode.includesTone) scheduleToneTimeline(restoredState.playbackPositionMs)
        return
      }
    }

    currentToneEvent = -1
    tonePlayer.stopTone()
    _uiState.value =
      state.copy(
        isTranscriptionPreparing = true,
        pendingShakuhachiLength = length,
        status = null,
      )
    lengthTranscriptionJob =
      viewModelScope.launch {
        try {
          val transcription =
            withContext(Dispatchers.Default) {
              AudioFileTranscriber(audioFileReader).transcribeSamples(
                audioSamples = audio.samples,
                sampleRate = audio.sampleRate,
                preferredLength = length,
                bpmOverride = ANNOTATION_BPM,
                lengthSelectionMode = TranscriptionLengthMode.KNOWN_LENGTH,
                includeSourceTempoEstimate = false,
                audioChannelSelection = state.audioChannelSelection,
              )
            }
          if (generation != lengthTranscriptionGeneration) return@launch
          val noteEvents =
            AnnotationTimelineEditor.fromTranscription(
              notes = transcription.notes,
              bpm = transcription.bpm,
              durationMs = audio.durationMs,
              leadingSilenceMs = transcription.leadingSilenceMs,
              notePitchEstimates = transcription.notePitchEstimates,
            )
          selectedPitchTable = ShakuhachiPitchDatabase.getPitchesWithRegister(transcription.length)
          manuallySelectedLength = transcription.length
          val hasPreviousBundledEdits = draft == null && state.selectedSong != null && undoHistory.isNotEmpty()
          undoHistory.clear()
          redoHistory.clear()
          val updatedState =
            _uiState.value.copy(
              notes = noteEvents,
              selectedEventIndex = null,
              canUndo = false,
              canRedo = false,
              pitchContour = transcription.pitchContour,
              sourceAudioBpm = transcription.sourceTempoEstimate?.bpm ?: state.sourceAudioBpm,
              sourceTempoConfidence = transcription.sourceTempoEstimate?.confidence ?: state.sourceTempoConfidence,
              shakuhachiLength = transcription.length,
              lengthCandidates =
                state.lengthCandidates.ifEmpty {
                  transcription.lengthCandidates.map { candidate -> candidate.length }
                },
              lengthIsAmbiguous = state.lengthIsAmbiguous,
              isTranscriptionPreparing = false,
              pendingShakuhachiLength = null,
              status =
                if (hasPreviousBundledEdits) {
                  "Your ${state.shakuhachiLength.value}-shaku review is saved; select that length again to restore it."
                } else {
                  null
                },
            )
          _uiState.value = updatedState
          activeDraft?.let { draft ->
            val events = noteEvents.map { event -> event.toDraftEvent() }
            activeDraft =
              draft.copy(
                length = transcription.length,
                resolvedLength = transcription.length,
                lengthCandidates = updatedState.lengthCandidates,
                lengthIsAmbiguous = updatedState.lengthIsAmbiguous,
                generatedEvents = events,
                reviewedEvents = events,
                pitchContour = transcription.pitchContour,
              )
            persistActiveDraft()
          }
          regenerateSoundModelSpectrogram()
          if (updatedState.isPlaying && updatedState.playbackMode.includesTone) {
            scheduleToneTimeline(updatedState.playbackPositionMs)
          }
        } catch (exception: CancellationException) {
          throw exception
        } catch (exception: Exception) {
          if (generation == lengthTranscriptionGeneration) {
            val currentState =
              _uiState.value.copy(
                isTranscriptionPreparing = false,
                pendingShakuhachiLength = null,
                status = "Could not transcribe at ${length.value} shaku: ${exception.message ?: "Unknown error"}",
              )
            _uiState.value = currentState
            if (currentState.isPlaying && currentState.playbackMode.includesTone) {
              scheduleToneTimeline(currentState.playbackPositionMs)
            }
          }
        }
      }
  }

  fun setGeneratedSongBpm(bpm: Int): Boolean {
    val state = _uiState.value
    if (state.hasDraftDurationMismatch || bpm !in ANNOTATION_MIN_BPM..ANNOTATION_MAX_BPM) return false
    if (state.generatedSongBpm == bpm) return true
    _uiState.value = state.copy(generatedSongBpm = bpm)
    persistActiveDraft()
    return true
  }

  fun onScreenEntered() {
    val state = _uiState.value
    val song = state.selectedSong
    if (song != null && !playerReady && !playerRequestActive && !playerFailed) {
      val recordingName = activeDraft?.audioPath ?: annotationRecordingNamesBySongId[song.id]
      if (recordingName != null) {
        preparePlayer(loadGeneration, if (activeDraft == null) "annotation-audio://$recordingName" else recordingName)
      }
    }
    val currentState = _uiState.value
    if (
      activeDraft != null &&
      currentState.spectrogram == null &&
      currentState.durationMs > 0L &&
      currentState.analysisStage == null &&
      !currentState.isSpectrogramPreparing &&
      !currentState.isTranscriptionPreparing &&
      !currentState.hasDraftDurationMismatch
    ) {
      refreshSpectrogram(currentState.spectrogramSource, force = true)
    }
  }

  fun onScreenExited() {
    stopPlayback()
    audioPlayer.stop()
    playerRequestGeneration++
    playerReady = false
    playerRequestActive = false
    _uiState.value = _uiState.value.copy(isAudioAvailable = false, isPreparing = false)
    lengthTranscriptionJob?.cancel()
    lengthTranscriptionGeneration++
    lengthTranscriptionJob = null
    val hadSpectrogramRefresh = spectrogramJob != null
    spectrogramJob?.cancel()
    spectrogramJob = null
    spectrogramGeneration++
    val currentState = _uiState.value
    if (currentState.isTranscriptionPreparing) {
      _uiState.value =
        currentState.copy(
          isTranscriptionPreparing = false,
          pendingShakuhachiLength = null,
        )
    }
    if (hadSpectrogramRefresh) {
      _uiState.update { state ->
        if (state.isSpectrogramPreparing) {
          state.copy(isSpectrogramPreparing = false, spectrogramGenerationProgress = 0f)
        } else {
          state
        }
      }
    }
  }

  fun setAudioChannelSelection(selection: AudioChannelSelection) {
    val state = _uiState.value
    if (selection == state.audioChannelSelection) return
    val draft = activeDraft ?: return
    if (
      !state.isLocalAudioDraft ||
      state.audioChannelCount < 2 ||
      state.isTranscriptionPreparing ||
      state.isSpectrogramPreparing ||
      state.analysisStage != null
    ) {
      return
    }
    if (state.hasDraftDurationMismatch || !state.canChangeAudioChannel || draft.generatedEvents != draft.reviewedEvents) {
      _uiState.value = state.copy(status = "Reimport the source to analyze another channel without replacing reviewed edits.")
      return
    }

    val resetDraft =
      draft.copy(
        durationMs = 0L,
        leadingSilenceMs = 0L,
        sourceAudioBpm = null,
        sourceTempoConfidence = null,
        resolvedLength = null,
        lengthCandidates = emptyList(),
        lengthIsAmbiguous = false,
        generatedEvents = emptyList(),
        reviewedEvents = emptyList(),
        pitchContour = emptyList(),
        audioPreparationReport = null,
        audioChannelSelection = selection,
      )
    val song = state.selectedSong ?: return
    stopPlayback()
    audioPlayer.stop()
    loadSong(song, resetDraft)
    persistActiveDraft()
  }

  fun setSpectrogramSource(source: AnnotationSpectrogramSource) {
    refreshSpectrogram(source)
  }

  private fun refreshSpectrogram(
    source: AnnotationSpectrogramSource,
    force: Boolean = false,
  ) {
    val state = _uiState.value
    val draft = activeDraft
    if (
      (!force && source == state.spectrogramSource) ||
      (state.spectrogram == null && !force) ||
      (state.isSpectrogramPreparing && !force) ||
      state.isTranscriptionPreparing ||
      draft == null ||
      draft.audioPath.isBlank()
    ) {
      return
    }

    val requestGeneration = ++spectrogramGeneration
    val requestLoadGeneration = loadGeneration
    spectrogramJob?.cancel()
    if (force) {
      loadedAudio = null
      activeDraft?.takeIf { currentDraft -> currentDraft.id == draft.id }?.let { currentDraft ->
        activeDraft = currentDraft.copy(audioPreparationReport = null)
      }
    }
    _uiState.value =
      state.copy(
        spectrogram = if (force) null else state.spectrogram,
        isSpectrogramPreparing = true,
        spectrogramGenerationProgress = 0f,
        audioPreparationReport = if (force) null else state.audioPreparationReport,
        status = null,
      )
    if (force && activeDraft?.id == draft.id) persistActiveDraft()
    spectrogramJob =
      viewModelScope.launch {
        val analysisContext = currentCoroutineContext()
        try {
          val audio = withContext(Dispatchers.IO) { loadAudio(draft.audioPath, state.audioChannelSelection) }
          analysisContext.ensureActive()
          require(audio.durationMs == state.durationMs) {
            "Source duration changed; reimport audio before changing its spectrogram view."
          }
          var preparationReport: AudioImportPreprocessingReport? = null
          val data =
            withContext(Dispatchers.Default) {
              if (source == AnnotationSpectrogramSource.CONDITIONED) {
                val report =
                  AudioImportPreprocessor.processInPlace(
                    samples = audio.samples,
                    sampleCount = audio.sampleCount,
                    sampleRate = audio.sampleRate,
                    profile = AudioPreparationProfile.ANNOTATION_V1,
                    sourceSampleCount = audio.sourceSampleCount,
                    sourceSampleRate = audio.sourceSampleRate,
                    ensureActive = { analysisContext.ensureActive() },
                  )
                if (force) preparationReport = report
              }
              val spectrogram =
                SpectrogramAnalyzer.analyze(
                  audio.samples,
                  audio.sampleRate,
                  sampleCount = audio.sampleCount,
                  onProgress = { progress ->
                    _uiState.update { current ->
                      if (requestGeneration == spectrogramGeneration && requestLoadGeneration == loadGeneration) {
                        current.copy(spectrogramGenerationProgress = progress.coerceIn(0f, 1f))
                      } else {
                        current
                      }
                    }
                  },
                  ensureActive = { analysisContext.ensureActive() },
                )
              if (force && source == AnnotationSpectrogramSource.ORIGINAL) {
                preparationReport =
                  AudioImportPreprocessor.processInPlace(
                    sampleCount = audio.sampleCount,
                    samples = audio.samples,
                    sampleRate = audio.sampleRate,
                    profile = AudioPreparationProfile.ANNOTATION_V1,
                    sourceSampleCount = audio.sourceSampleCount,
                    sourceSampleRate = audio.sourceSampleRate,
                    ensureActive = { analysisContext.ensureActive() },
                  )
              }
              spectrogram
            }
          if (requestGeneration != spectrogramGeneration || requestLoadGeneration != loadGeneration) return@launch
          _uiState.update {
            it.copy(
              spectrogram = data,
              spectrogramSource = source,
              isSpectrogramPreparing = false,
              spectrogramGenerationProgress = 1f,
              audioPreparationReport = preparationReport ?: it.audioPreparationReport,
            )
          }
          val refreshedReport = preparationReport
          if (force && refreshedReport != null) {
            val currentDraft = activeDraft
            if (currentDraft != null && currentDraft.id == draft.id) {
              loadedAudio = audio
              activeDraft = currentDraft.copy(audioPreparationReport = refreshedReport)
              persistActiveDraft()
            }
          }
        } catch (exception: CancellationException) {
          throw exception
        } catch (exception: Exception) {
          if (requestGeneration == spectrogramGeneration && requestLoadGeneration == loadGeneration) {
            _uiState.update {
              it.copy(
                isSpectrogramPreparing = false,
                spectrogramGenerationProgress = 0f,
                status = exception.message ?: "Could not prepare the audio spectrogram.",
              )
            }
          }
        } finally {
          if (requestGeneration == spectrogramGeneration) spectrogramJob = null
        }
      }
  }

  fun togglePlayback() {
    if (_uiState.value.isPlaying) {
      pausePlayback()
    } else {
      startPlayback()
    }
  }

  fun playSelectedEventWithContext(
    eventIndex: Int,
    contextMs: Long = DEFAULT_REVIEW_CONTEXT_MS,
    loop: Boolean = false,
  ): Boolean {
    val state = _uiState.value
    val event = state.notes.getOrNull(eventIndex) ?: return false
    if (state.hasDraftDurationMismatch || state.isTranscriptionPreparing) return false
    if (state.playbackMode.includesAudio && (state.isPreparing || !state.isAudioAvailable || !playerReady)) return false
    if (state.playbackMode.includesTone && (!analysisReady || tonePlaybackEvents(state).isEmpty())) return false
    if (state.isPlaying) pausePlayback()
    val contextBeforeMs = contextMs.coerceAtLeast(0L).coerceAtMost(event.startMs)
    val contextAfterMs =
      contextMs.coerceAtLeast(0L).coerceAtMost((state.durationMs - event.endMs).coerceAtLeast(0L))
    val span = PlaybackSpan(event.startMs - contextBeforeMs, event.endMs + contextAfterMs)
    movePlayhead(span.startMs)
    playbackSpan = span
    _uiState.value = _uiState.value.copy(isLoopingSpan = loop)
    startPlayback()
    return _uiState.value.isPlaying || tonePreparationJob?.isActive == true
  }

  fun startPlayback() {
    val state = _uiState.value
    if (state.selectedSong == null || state.durationMs <= 0L || state.isTranscriptionPreparing) return
    if (state.playbackMode.includesAudio && (state.isPreparing || !state.isAudioAvailable || !playerReady)) return
    if (state.playbackMode.includesTone && (!analysisReady || tonePlaybackEvents(state).isEmpty())) return
    if (state.playbackMode.includesTone) {
      if (tonePreparationJob?.isActive == true) return
      tonePreparationJob =
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
          val outputFailure = tonePlayer.prepare().exceptionOrNull()
          if (outputFailure != null && _uiState.value.playbackMode.includesTone) {
            _uiState.value = _uiState.value.copy(status = toneOutputFailureMessage(outputFailure))
            return@launch
          }
          startPlaybackPrepared()
        }
      return
    }
    startPlaybackPrepared()
  }

  private fun startPlaybackPrepared() {
    val state = _uiState.value
    if (state.selectedSong == null || state.durationMs <= 0L || state.isTranscriptionPreparing) return
    if (state.playbackMode.includesAudio && (state.isPreparing || !state.isAudioAvailable || !playerReady)) return
    if (state.playbackMode.includesTone && (!analysisReady || tonePlaybackEvents(state).isEmpty())) return
    playbackStartPositionMs = state.playbackPositionMs
    playbackStartTimeMs = MonotonicTime.nowMs()
    sampleClockTonePlayer?.let { player ->
      sampleClockTransport?.startOrResume(
        positionMs = state.playbackPositionMs,
        samplePosition = player.currentSamplePosition(),
        speed = state.playbackSpeed.factor,
      )
    }
    if (state.playbackMode.includesAudio) audioPlayer.play()
    _uiState.value = state.copy(isPlaying = true)
    if (state.playbackMode.includesTone) scheduleToneTimeline(state.playbackPositionMs)
    startPositionUpdates()
  }

  fun pausePlayback() {
    tonePreparationJob?.cancel()
    tonePreparationJob = null
    val state = _uiState.value
    val sampleClockPosition =
      sampleClockTonePlayer?.let { player -> sampleClockTransport?.pause(player.currentSamplePosition()) }
    val position =
      if (!state.isPlaying) {
        state.playbackPositionMs
      } else if (state.playbackMode.includesAudio) {
        audioPlayer.currentPositionMs()
      } else {
        sampleClockPosition ?: currentSourcePosition(state, MonotonicTime.nowMs())
      }
    playbackSpan = null
    audioPlayer.pause()
    positionJob?.cancel()
    positionJob = null
    currentToneEvent = -1
    tonePlayer.stopTone()
    _uiState.value = _uiState.value.copy(isPlaying = false, isLoopingSpan = false, playbackPositionMs = position)
  }

  fun stopPlayback() {
    pausePlayback()
    if (_uiState.value.isAudioAvailable && playerReady) audioPlayer.seekTo(0L)
    _uiState.value = _uiState.value.copy(playbackPositionMs = 0L)
  }

  fun seekTo(positionMs: Long) {
    playbackSpan = null
    if (_uiState.value.isLoopingSpan) _uiState.value = _uiState.value.copy(isLoopingSpan = false)
    movePlayhead(positionMs)
  }

  private fun movePlayhead(positionMs: Long) {
    val state = _uiState.value
    val position = positionMs.coerceIn(0L, state.durationMs)
    if (state.isAudioAvailable && playerReady) audioPlayer.seekTo(position)
    playbackStartPositionMs = position
    playbackStartTimeMs = MonotonicTime.nowMs()
    sampleClockTonePlayer?.let { player -> sampleClockTransport?.seek(position, player.currentSamplePosition()) }
    currentToneEvent = -1
    tonePlayer.stopTone()
    _uiState.value = state.copy(playbackPositionMs = position)
    if (state.isPlaying && state.playbackMode.includesTone) scheduleToneTimeline(position)
  }

  fun setPlaybackSpeed(speed: AnnotationPlaybackSpeed) {
    val state = _uiState.value
    if (state.playbackSpeed == speed) return
    val now = MonotonicTime.nowMs()
    val position = if (state.isPlaying) currentSourcePosition(state, now) else state.playbackPositionMs
    audioPlayer.setPlaybackSpeed(speed.factor)
    sampleClockTonePlayer?.let { player ->
      sampleClockTransport?.setSpeed(speed.factor, player.currentSamplePosition())
    }
    playbackStartPositionMs = position
    playbackStartTimeMs = now
    _uiState.value = state.copy(playbackSpeed = speed, playbackPositionMs = position)
    if (state.isPlaying && state.playbackMode.includesTone) {
      currentToneEvent = -1
      scheduleToneTimeline(position)
    }
  }

  fun setPlaybackMode(mode: AnnotationPlaybackMode) {
    val state = _uiState.value
    if (mode.includesHumanNotation && state.humanReferenceEvents.isEmpty()) return
    if (state.playbackMode == mode) return
    val position = if (state.isPlaying) currentSourcePosition(state, MonotonicTime.nowMs()) else state.playbackPositionMs
    if (state.isPlaying && mode.includesTone) {
      pausePlayback()
      _uiState.value = _uiState.value.copy(playbackMode = mode, playbackPositionMs = position)
      startPlayback()
      return
    }
    if (state.isPlaying) {
      if (mode.includesAudio) {
        if (!state.isAudioAvailable || !playerReady) {
          pausePlayback()
        } else {
          audioPlayer.seekTo(position)
          audioPlayer.play()
        }
      } else {
        audioPlayer.pause()
      }
      playbackStartPositionMs = position
      sampleClockTonePlayer?.let { player ->
        sampleClockTransport?.seek(position, player.currentSamplePosition())
      }
      playbackStartTimeMs = MonotonicTime.nowMs()
      currentToneEvent = -1
      tonePlayer.stopTone()
    }
    _uiState.value = _uiState.value.copy(playbackMode = mode, playbackPositionMs = position)
  }

  fun loadAnnotations(text: String): String? {
    val document =
      try {
        AnnotationTextCodec.parse(text)
      } catch (exception: IllegalArgumentException) {
        return exception.message ?: "Annotation text is invalid."
      } catch (exception: IllegalStateException) {
        return exception.message ?: "Annotation text is invalid."
      }
    val state = _uiState.value
    if (state.hasDraftDurationMismatch) return "Source duration changed; this draft is protected from replacement."
    val song = state.selectedSong ?: return "Select a recording before loading annotations."
    if (document.sourceFingerprint != null) {
      if (document.sourceFingerprint != state.draftSourceFingerprint) {
        return "These annotations are for a different recording."
      }
    } else if (document.songId != song.id) {
      return "These annotations are for a different recording."
    }
    if (document.durationMs != state.durationMs) return "The annotation duration does not match this recording."
    if (state.isTranscriptionPreparing) return "Wait for transcription to finish before loading annotations."
    if (state.isPlaying) pausePlayback()
    manuallySelectedLength = document.shakuhachiLength
    selectedPitchTable = ShakuhachiPitchDatabase.getPitchesWithRegister(document.shakuhachiLength)
    val currentState = _uiState.value
    rememberUndo(currentState)
    _uiState.value =
      currentState.copy(
        notes = document.events,
        selectedEventIndex = document.events.indices.firstOrNull(),
        canUndo = undoHistory.isNotEmpty(),
        canRedo = false,
        shakuhachiLength = document.shakuhachiLength,
        pendingShakuhachiLength = null,
      )
    persistActiveDraft()
    currentToneEvent = -1
    regenerateSoundModelSpectrogram()
    return null
  }

  fun exportReviewBackup(): String? {
    val state = _uiState.value
    val draft = activeDraft ?: return null
    if (
      !state.isLocalAudioDraft ||
      state.hasDraftDurationMismatch ||
      state.isTranscriptionPreparing ||
      state.durationMs <= 0L ||
      draft.durationMs != state.durationMs ||
      state.draftSourceFingerprint != draft.sourceFingerprint
    ) {
      return null
    }
    return AnnotationReviewBackupCodec.format(
      AnnotationReviewBackup(
        version = 1,
        sourceFingerprint = draft.sourceFingerprint,
        durationMs = state.durationMs,
        leadingSilenceMs = draft.leadingSilenceMs,
        generatedSongBpm = state.generatedSongBpm,
        length = state.shakuhachiLength,
        generatedEvents = draft.generatedEvents,
        reviewedEvents = state.notes.map { event -> event.toDraftEvent() },
        pitchContour = state.pitchContour,
        sourceAudioBpm = state.sourceAudioBpm,
        sourceTempoConfidence = state.sourceTempoConfidence,
        audioChannelSelection = state.audioChannelSelection,
      ),
    )
  }

  fun loadReviewBackup(text: String): String? {
    val backup =
      try {
        AnnotationReviewBackupCodec.parse(text)
      } catch (exception: IllegalArgumentException) {
        return exception.message ?: "Review backup is invalid."
      } catch (exception: IllegalStateException) {
        return exception.message ?: "Review backup is invalid."
      }
    val state = _uiState.value
    if (state.hasDraftDurationMismatch) return "Source duration changed; this draft is protected from replacement."
    if (state.isTranscriptionPreparing) return "Wait for transcription to finish before restoring a review backup."
    val draft = activeDraft ?: return "Import the original audio before restoring a review backup."
    if (!state.isLocalAudioDraft || state.draftSourceFingerprint != draft.sourceFingerprint) {
      return "Import the original audio before restoring a review backup."
    }
    if (backup.sourceFingerprint != draft.sourceFingerprint) return "This review backup belongs to a different audio file."
    if (backup.durationMs != state.durationMs || backup.durationMs != draft.durationMs) {
      return "The review backup duration does not match this recording."
    }
    val channelSelectionChanged = backup.audioChannelSelection != state.audioChannelSelection
    if (state.isPlaying) pausePlayback()
    manuallySelectedLength = backup.length
    selectedPitchTable = ShakuhachiPitchDatabase.getPitchesWithRegister(backup.length)
    val currentState = _uiState.value
    val reviewedEvents =
      backup.reviewedEvents.map { event ->
        AnnotationNoteEvent(event.startMs, event.endMs, event.note, event.acousticPitchEstimate, event.reviewDecision)
      }
    rememberUndo(currentState)
    activeDraft =
      draft.copy(
        durationMs = backup.durationMs,
        leadingSilenceMs = backup.leadingSilenceMs,
        generatedSongBpm = backup.generatedSongBpm,
        length = backup.length,
        resolvedLength = backup.length,
        generatedEvents = backup.generatedEvents,
        reviewedEvents = backup.reviewedEvents,
        pitchContour = backup.pitchContour,
        sourceAudioBpm = backup.sourceAudioBpm,
        sourceTempoConfidence = backup.sourceTempoConfidence,
        audioChannelSelection = backup.audioChannelSelection,
      )
    _uiState.value =
      currentState.copy(
        notes = reviewedEvents,
        selectedEventIndex = reviewedEvents.indices.firstOrNull(),
        canUndo = undoHistory.isNotEmpty(),
        canRedo = false,
        shakuhachiLength = backup.length,
        pendingShakuhachiLength = null,
        generatedSongBpm = backup.generatedSongBpm,
        sourceAudioBpm = backup.sourceAudioBpm,
        sourceTempoConfidence = backup.sourceTempoConfidence,
        pitchContour = backup.pitchContour,
        audioChannelSelection = backup.audioChannelSelection,
      )
    persistActiveDraft()
    currentToneEvent = -1
    regenerateSoundModelSpectrogram()
    if (channelSelectionChanged) refreshSpectrogram(currentState.spectrogramSource, force = true)
    return null
  }

  fun useReviewedResult(): ShakuhachiSong? {
    val state = _uiState.value
    val draft = activeDraft ?: return null
    val sourceSong = state.selectedSong ?: return null
    if (state.hasDraftDurationMismatch || state.isTranscriptionPreparing || state.durationMs <= 0L) return null

    val songNotes = ArrayList<ShakuhachiNoteWithRegister>(state.notes.size + 1)
    var cursorMs = 0L
    state.notes.forEach { event ->
      if (event.startMs > cursorMs) {
        songNotes.add(reviewedRest(event.startMs - cursorMs, state.generatedSongBpm))
      }
      val eventDurationMs = event.endMs - event.startMs
      val durationUnits = (eventDurationMs * state.generatedSongBpm + 7_500L) / 15_000L
      val note =
        event.note
          ?.volumeSegment(0.0, 1.0)
          ?.copy(
            noteDuration = durationUnits.coerceAtLeast(1L).toInt(),
            measuredDurationMs = eventDurationMs,
          ) ?: reviewedRest(eventDurationMs, state.generatedSongBpm)
      songNotes.add(note)
      cursorMs = event.endMs
    }
    if (cursorMs < state.durationMs) songNotes.add(reviewedRest(state.durationMs - cursorMs, state.generatedSongBpm))
    if (songNotes.isEmpty()) return null
    return ShakuhachiSong(
      id = draft.id,
      title = sourceSong.title,
      notes = songNotes,
      recommendedLength = state.shakuhachiLength,
      initialTempoBpm = state.generatedSongBpm.toFloat(),
      source = SongSource.IMPORTED,
    )
  }

  private fun reviewedRest(
    durationMs: Long,
    generatedSongBpm: Int,
  ): ShakuhachiNoteWithRegister {
    val durationUnits = (durationMs * generatedSongBpm + 7_500L) / 15_000L
    return ShakuhachiNoteWithRegister(
      note = ShakuhachiNote.REST,
      register = ShakuhachiRegister.OTSU,
      noteDuration = durationUnits.coerceAtLeast(1L).toInt(),
      measuredDurationMs = durationMs,
    )
  }

  fun selectEvent(eventIndex: Int) {
    val state = _uiState.value
    if (eventIndex !in state.notes.indices || state.selectedEventIndex == eventIndex) return
    _uiState.value = state.copy(selectedEventIndex = eventIndex)
  }

  fun setReviewDecision(
    eventIndex: Int,
    decision: AnnotationReviewDecision?,
  ): Boolean {
    val state = _uiState.value
    if (state.hasDraftDurationMismatch || state.isTranscriptionPreparing) return false
    val event = state.notes.getOrNull(eventIndex) ?: return false
    if (event.reviewDecision == decision) return false
    val updatedNotes = state.notes.toMutableList()
    updatedNotes[eventIndex] = event.copy(reviewDecision = decision)
    _uiState.value = state.copy(notes = updatedNotes)
    persistActiveDraft()
    return true
  }

  fun undo(): Boolean {
    val state = _uiState.value
    if (state.hasDraftDurationMismatch || undoHistory.isEmpty()) return false
    redoHistory.add(TimelineSnapshot(state.notes, state.selectedEventIndex))
    restoreTimeline(undoHistory.removeAt(undoHistory.lastIndex))
    return true
  }

  fun redo(): Boolean {
    val state = _uiState.value
    if (state.hasDraftDurationMismatch || redoHistory.isEmpty()) return false
    undoHistory.add(TimelineSnapshot(state.notes, state.selectedEventIndex))
    restoreTimeline(redoHistory.removeAt(redoHistory.lastIndex))
    return true
  }

  fun addBoundary(positionMs: Long): Boolean {
    val state = _uiState.value
    if (state.hasDraftDurationMismatch) return false
    val edited = AnnotationTimelineEditor.split(state.notes, positionMs)
    return applyTimelineEdit(edited)
  }

  fun splitSelectedEventAtPlayhead(eventIndex: Int): Boolean {
    val state = _uiState.value
    if (state.hasDraftDurationMismatch || state.isTranscriptionPreparing) return false
    if (!AnnotationTimelineEditor.canSplitAt(state.notes, eventIndex, state.playbackPositionMs)) return false
    val edited = AnnotationTimelineEditor.split(state.notes, state.playbackPositionMs)
    return applyTimelineEdit(edited, selectedEventIndex = eventIndex + 1)
  }

  fun removeBoundary(boundaryIndex: Int): Boolean {
    val state = _uiState.value
    if (state.hasDraftDurationMismatch) return false
    val edited = AnnotationTimelineEditor.mergeAtBoundary(state.notes, boundaryIndex)
    return applyTimelineEdit(edited)
  }

  fun setEventBounds(
    eventIndex: Int,
    startMs: Long,
    endMs: Long,
  ): Boolean {
    val state = _uiState.value
    if (state.hasDraftDurationMismatch) return false
    val current = state.notes.getOrNull(eventIndex) ?: return false
    if (current.startMs == startMs && current.endMs == endMs) return true
    val edited = AnnotationTimelineEditor.setBounds(state.notes, eventIndex, startMs, endMs, state.durationMs)
    return applyTimelineEdit(edited)
  }

  fun markEventAsRest(eventIndex: Int): Boolean {
    val state = _uiState.value
    if (state.hasDraftDurationMismatch) return false
    return applyTimelineEdit(AnnotationTimelineEditor.setRest(state.notes, eventIndex))
  }

  fun deleteNote(eventIndex: Int) {
    val state = _uiState.value
    if (state.hasDraftDurationMismatch) return
    val edited = AnnotationTimelineEditor.deleteNote(state.notes, eventIndex, state.generatedSongBpm)
    val selectedIndex =
      if (state.selectedEventIndex == eventIndex && edited !== state.notes) {
        (eventIndex - 1).coerceAtLeast(0).coerceAtMost(edited.lastIndex)
      } else {
        state.selectedEventIndex
      }
    applyTimelineEdit(edited, selectedEventIndex = selectedIndex)
  }

  fun changeNote(
    eventIndex: Int,
    note: ShakuhachiNote,
    register: ShakuhachiRegister,
  ) {
    val state = _uiState.value
    if (state.hasDraftDurationMismatch) return
    applyTimelineEdit(AnnotationTimelineEditor.changeNote(state.notes, eventIndex, note, register))
  }

  fun shiftNoteStart(
    eventIndex: Int,
    direction: Int,
  ): Boolean {
    val state = _uiState.value
    if (state.hasDraftDurationMismatch) return false
    return applyTimelineEdit(AnnotationTimelineEditor.shiftStart(state.notes, eventIndex, direction))
  }

  fun shiftNoteEnd(
    eventIndex: Int,
    direction: Int,
  ): Boolean {
    val state = _uiState.value
    if (state.hasDraftDurationMismatch) return false
    return applyTimelineEdit(AnnotationTimelineEditor.shiftEnd(state.notes, eventIndex, direction, state.durationMs))
  }

  private fun applyTimelineEdit(
    edited: List<AnnotationNoteEvent>,
    selectedEventIndex: Int? = _uiState.value.selectedEventIndex,
  ): Boolean {
    val state = _uiState.value
    if (edited === state.notes) return false
    val position =
      if (state.isPlaying) {
        currentSourcePosition(state, MonotonicTime.nowMs())
      } else {
        state.playbackPositionMs
      }
    val reviewedEdits = markChangedEventsCorrected(state.notes, edited)
    rememberUndo(state)
    _uiState.value =
      state.copy(
        notes = reviewedEdits,
        playbackPositionMs = position,
        selectedEventIndex = selectedEventIndex,
        canUndo = undoHistory.isNotEmpty(),
        canRedo = false,
      )
    persistActiveDraft()
    currentToneEvent = -1
    val updatedState = _uiState.value
    if (updatedState.isPlaying && updatedState.playbackMode.includesTone && !updatedState.isTranscriptionPreparing) {
      scheduleToneTimeline(position)
    } else {
      tonePlayer.stopTone()
    }
    regenerateSoundModelSpectrogram()
    return true
  }

  private fun rememberUndo(state: AnnotationUiState) {
    if (undoHistory.size == MAX_UNDO_HISTORY) undoHistory.removeAt(0)
    undoHistory.add(TimelineSnapshot(state.notes, state.selectedEventIndex))
    redoHistory.clear()
  }

  private fun restoreTimeline(snapshot: TimelineSnapshot) {
    val state = _uiState.value
    val position =
      if (state.isPlaying) {
        currentSourcePosition(state, MonotonicTime.nowMs())
      } else {
        state.playbackPositionMs
      }
    _uiState.value =
      state.copy(
        notes = snapshot.notes,
        playbackPositionMs = position,
        selectedEventIndex = snapshot.selectedEventIndex,
        canUndo = undoHistory.isNotEmpty(),
        canRedo = redoHistory.isNotEmpty(),
      )
    persistActiveDraft()
    currentToneEvent = -1
    val updatedState = _uiState.value
    if (updatedState.isPlaying && updatedState.playbackMode.includesTone && !updatedState.isTranscriptionPreparing) {
      scheduleToneTimeline(position)
    } else {
      tonePlayer.stopTone()
    }
    regenerateSoundModelSpectrogram()
  }

  suspend fun flushDraft(): Boolean {
    val draft = activeDraft ?: return true
    draftSaveJob?.cancelAndJoin()
    draftSaveJob = null
    return try {
      withContext(Dispatchers.IO) {
        draftSaveMutex.withLock { draftStorage.save(activeDraft ?: draft) }
      }
      true
    } catch (exception: CancellationException) {
      throw exception
    } catch (exception: Exception) {
      _uiState.value = _uiState.value.copy(status = "Local draft was not saved: ${exception.message ?: "storage error"}")
      false
    }
  }

  override fun onCleared() {
    positionJob?.cancel()
    analysisJob?.cancel()
    lengthTranscriptionJob?.cancel()
    soundModelJob?.cancel()
    tonePlayer.stopTone()
    audioPlayer.stop()
    super.onCleared()
  }

  private fun persistActiveDraft() {
    val draft = activeDraft ?: return
    val state = _uiState.value
    val updated =
      draft.copy(
        length = state.shakuhachiLength,
        reviewedEvents = state.notes.map { event -> event.toDraftEvent() },
        generatedSongBpm = state.generatedSongBpm,
        sourceAudioBpm = state.sourceAudioBpm,
        sourceTempoConfidence = state.sourceTempoConfidence,
        audioChannelSelection = state.audioChannelSelection,
      )
    activeDraft = updated
    _uiState.value =
      _uiState.value.copy(
        canChangeAudioChannel =
          updated.generatedEvents == updated.reviewedEvents && !state.hasDraftDurationMismatch,
      )
    draftSaveJob?.cancel()
    draftSaveJob =
      viewModelScope.launch(Dispatchers.IO) {
        try {
          draftSaveMutex.withLock { draftStorage.save(updated) }
        } catch (exception: CancellationException) {
          throw exception
        } catch (exception: Exception) {
          _uiState.value = _uiState.value.copy(status = "Local draft was not saved: ${exception.message ?: "storage error"}")
        }
      }
  }

  private fun AnnotationNoteEvent.toDraftEvent(): AnnotationDraftEvent =
    AnnotationDraftEvent(startMs, endMs, note, acousticPitchEstimate, reviewDecision)

  private fun regenerateSoundModelSpectrogram() {
    val state = _uiState.value
    if (state.durationMs <= 0L || selectedPitchTable.isEmpty()) return
    val generation = ++soundModelGeneration
    soundModelJob?.cancel()
    val events = state.notes
    val pitches = selectedPitchTable
    val durationMs = state.durationMs
    val previous = soundModelRenderCache
    _uiState.update { current ->
      current.copy(
        isSoundModelPreparing = true,
        soundModelGenerationProgress = 0f,
        soundModelRenderGeneration = generation,
        soundModelError = null,
      )
    }
    soundModelJob =
      viewModelScope.launch {
        val context = currentCoroutineContext()
        try {
          val rendered =
            withContext(Dispatchers.Default) {
              AnnotationSoundModelRenderer.renderRowsCached(
                events = events,
                pitches = pitches,
                durationMs = durationMs,
                rowDurationMs = ANNOTATION_TIMELINE_ROW_DURATION_MS,
                previous = previous,
                ensureActive = { context.ensureActive() },
                onProgress = { progress ->
                  _uiState.publishSoundModelProgress(generation, progress)
                },
              )
            }
          if (generation == soundModelGeneration) {
            soundModelRenderCache = rendered
            _uiState.value =
              _uiState.value.copy(
                soundModelSpectrograms = rendered.rows,
                isSoundModelPreparing = false,
                soundModelGenerationProgress = 1f,
                soundModelError = null,
              )
          }
        } catch (exception: CancellationException) {
          throw exception
        } catch (exception: Exception) {
          if (generation == soundModelGeneration) {
            _uiState.value =
              _uiState.value.copy(
                soundModelSpectrograms = null,
                isSoundModelPreparing = false,
                soundModelError = exception.message ?: "Could not render harmonic-model spectrogram.",
              )
          }
        }
      }
  }

  private fun loadSong(
    song: ShakuhachiSong,
    importedDraft: AudioAnnotationDraft? = null,
  ) {
    lengthTranscriptionGeneration++
    lengthTranscriptionJob?.cancel()
    lengthTranscriptionJob = null
    spectrogramJob?.cancel()
    spectrogramJob = null
    spectrogramGeneration++
    loadedAudio = null
    val generation = ++loadGeneration
    soundModelGeneration++
    soundModelJob?.cancel()
    playerReady = false
    analysisReady = false
    playerFailed = false
    playerFailureMessage = null
    selectedPitchTable = emptyList()
    activeDraft = importedDraft
    undoHistory.clear()
    redoHistory.clear()
    playbackSpan = null
    val availableSongs =
      if (importedDraft != null) {
        listOf(song) + annotationSongs.filter { candidate -> candidate.id != song.id }
      } else {
        annotationSongs
      }
    val initialHumanReference =
      if (importedDraft == null && AnnotationTimelineEditor.usesHumanScorePlayback(song.id)) {
        AnnotationTimelineEditor.fromHumanReference(song, ANNOTATION_BPM, 0L)
      } else {
        emptyList()
      }
    val requestedLengthMode =
      importedDraft?.lengthSelectionMode
        ?: if (manuallySelectedLength == null) {
          TranscriptionLengthMode.AUTOMATIC
        } else {
          TranscriptionLengthMode.KNOWN_LENGTH
        }
    val preferredLength =
      importedDraft?.preferredLength
        ?: importedDraft?.length
        ?: manuallySelectedLength
        ?: ShakuhachiLength.L_1_8
    val resolvedLength =
      importedDraft?.resolvedLength
        ?: if (importedDraft == null) {
          manuallySelectedLength
        } else {
          importedDraft.takeIf { draft -> draft.lengthSelectionMode == TranscriptionLengthMode.KNOWN_LENGTH }?.length
        }
    val transcriptionLengthMode =
      if (resolvedLength == null) requestedLengthMode else TranscriptionLengthMode.KNOWN_LENGTH
    val audioChannelSelection = importedDraft?.audioChannelSelection ?: AudioChannelSelection.MIX

    _uiState.value =
      AnnotationUiState(
        songs = availableSongs,
        selectedSong = song,
        playbackMode =
          if (initialHumanReference.isNotEmpty()) {
            AnnotationPlaybackMode.AUDIO_HUMAN
          } else {
            AnnotationPlaybackMode.AUDIO
          },
        humanReferenceEvents = initialHumanReference,
        playbackSpeed = _uiState.value.playbackSpeed,
        isPreparing = true,
        analysisStage = AnnotationAnalysisStage.DECODING,
        shakuhachiLength = resolvedLength ?: preferredLength,
        lengthSelectionMode = requestedLengthMode,
        lengthCandidates = importedDraft?.lengthCandidates.orEmpty(),
        lengthIsAmbiguous = importedDraft?.lengthIsAmbiguous ?: false,
        generatedSongBpm = importedDraft?.generatedSongBpm ?: ANNOTATION_BPM,
        sourceAudioBpm = importedDraft?.sourceAudioBpm,
        sourceTempoConfidence = importedDraft?.sourceTempoConfidence,
        isLocalAudioDraft = importedDraft != null,
        draftSourceFingerprint = importedDraft?.sourceFingerprint,
        spectrogramSource =
          if (importedDraft == null) {
            AnnotationSpectrogramSource.ORIGINAL
          } else {
            AnnotationSpectrogramSource.CONDITIONED
          },
        audioPreparationReport = importedDraft?.audioPreparationReport,
        audioChannelSelection = audioChannelSelection,
        canChangeAudioChannel =
          importedDraft?.let { draft -> draft.generatedEvents == draft.reviewedEvents } ?: false,
      )
    val recordingName = importedDraft?.audioPath ?: annotationRecordingNamesBySongId[song.id] ?: return
    val playerPath = if (importedDraft == null) "annotation-audio://$recordingName" else recordingName
    preparePlayer(generation, playerPath)
    analysisJob?.cancel()
    analysisJob =
      viewModelScope.launch {
        try {
          val audioPath =
            if (importedDraft == null || playerPath.startsWith("annotation-audio://")) {
              "$playerPath.wav"
            } else {
              playerPath
            }
          val audio =
            withContext(Dispatchers.IO) {
              loadAudio(audioPath, audioChannelSelection)
            }
          if (generation != loadGeneration) return@launch
          val analysisContext = currentCoroutineContext()
          val shouldPreprocessImportedAudio = importedDraft != null && !playerPath.startsWith("annotation-audio://")
          val preparationResult =
            if (shouldPreprocessImportedAudio) {
              _uiState.update { it.copy(analysisStage = AnnotationAnalysisStage.PREPROCESSING) }
              withContext(Dispatchers.Default) {
                val estimate =
                  TempoDetector.detect(
                    audio.samples,
                    audio.sampleRate,
                    sampleCount = audio.sampleCount,
                    ensureActive = { analysisContext.ensureActive() },
                  )
                val report =
                  AudioImportPreprocessor.processInPlace(
                    samples = audio.samples,
                    sampleRate = audio.sampleRate,
                    profile = AudioPreparationProfile.ANNOTATION_V1,
                    sourceSampleCount = audio.sourceSampleCount,
                    sampleCount = audio.sampleCount,
                    sourceSampleRate = audio.sourceSampleRate,
                    ensureActive = { analysisContext.ensureActive() },
                  )
                estimate to report
              }
            } else {
              null
            }
          val rawSourceTempoEstimate = preparationResult?.first
          val audioPreparationReport = preparationResult?.second ?: importedDraft?.audioPreparationReport
          if (generation != loadGeneration) return@launch
          _uiState.update {
            it.copy(analysisStage = AnnotationAnalysisStage.TRANSCRIBING, isSpectrogramPreparing = true)
          }
          val result =
            coroutineScope {
              val transcription =
                async(Dispatchers.Default) {
                  AudioFileTranscriber(audioFileReader).transcribeSamples(
                    audioSamples = audio.samples,
                    audioSampleCount = audio.sampleCount,
                    sampleRate = audio.sampleRate,
                    preferredLength = preferredLength,
                    bpmOverride = ANNOTATION_BPM,
                    includeSourceTempoEstimate = !shouldPreprocessImportedAudio,
                    lengthSelectionMode = transcriptionLengthMode,
                    audioChannelSelection = audioChannelSelection,
                    ensureActive = { analysisContext.ensureActive() },
                  )
                }
              val spectrogram =
                async {
                  val data =
                    withContext(Dispatchers.Default) {
                      SpectrogramAnalyzer.analyze(
                        audio.samples,
                        audio.sampleRate,
                        sampleCount = audio.sampleCount,
                        onProgress = { progress ->
                          _uiState.update { state ->
                            if (generation == loadGeneration) {
                              state.copy(spectrogramGenerationProgress = progress.coerceIn(0f, 1f))
                            } else {
                              state
                            }
                          }
                        },
                        ensureActive = { analysisContext.ensureActive() },
                      )
                    }
                  if (generation == loadGeneration) {
                    _uiState.update { it.copy(isSpectrogramPreparing = false) }
                  }
                  data
                }
              val analyzedTranscription = transcription.await()
              val transcriptionResult =
                if (shouldPreprocessImportedAudio) {
                  analyzedTranscription.copy(sourceTempoEstimate = rawSourceTempoEstimate)
                } else {
                  analyzedTranscription
                }
              if (generation == loadGeneration) {
                _uiState.update { it.copy(analysisStage = AnnotationAnalysisStage.BUILDING_TIMELINE) }
              }
              transcriptionResult to spectrogram.await()
            }
          if (generation != loadGeneration) return@launch
          loadedAudio = audio
          val transcription = result.first
          val durationMs = audio.durationMs
          val reusableDraft = importedDraft?.takeIf { draft -> draft.durationMs > 0L && draft.durationMs == durationMs }
          val durationChanged = importedDraft != null && importedDraft.durationMs > 0L && importedDraft.durationMs != durationMs
          val generatedEvents =
            reusableDraft?.generatedEvents?.map { event ->
              AnnotationNoteEvent(event.startMs, event.endMs, event.note, event.acousticPitchEstimate)
            } ?: AnnotationTimelineEditor.fromTranscription(
              notes = transcription.notes,
              bpm = transcription.bpm,
              durationMs = durationMs,
              leadingSilenceMs = transcription.leadingSilenceMs,
              notePitchEstimates = transcription.notePitchEstimates,
            )
          val reviewDraft = if (durationChanged) importedDraft else reusableDraft
          val savedReview =
            reviewDraft?.reviewedEvents?.map { event ->
              AnnotationNoteEvent(event.startMs, event.endMs, event.note, event.acousticPitchEstimate, event.reviewDecision)
            }
          val noteEvents = savedReview ?: generatedEvents
          val humanReferenceEvents =
            if (initialHumanReference.isNotEmpty()) {
              initialHumanReference
            } else if (importedDraft == null) {
              AnnotationTimelineEditor.fromHumanReference(
                song,
                ANNOTATION_BPM,
                generatedEvents.firstOrNull { event -> event.note != null }?.startMs ?: 0L,
              )
            } else {
              emptyList()
            }
          val effectiveLength =
            reusableDraft?.resolvedLength
              ?: reusableDraft
                ?.takeIf { draft -> draft.lengthSelectionMode == TranscriptionLengthMode.KNOWN_LENGTH }
                ?.length
              ?: transcription.length
          val effectiveLengthCandidates =
            reusableDraft?.lengthCandidates?.takeIf { lengths -> lengths.isNotEmpty() }
              ?: transcription.lengthCandidates.map { candidate -> candidate.length }
          val effectiveLengthIsAmbiguous =
            reusableDraft?.takeIf { draft -> draft.lengthCandidates.isNotEmpty() }?.lengthIsAmbiguous
              ?: transcription.lengthIsAmbiguous
          val evidenceDraft = if (durationChanged) importedDraft else reusableDraft
          val evidenceContour =
            evidenceDraft?.pitchContour?.takeIf { contour -> contour.isNotEmpty() } ?: transcription.pitchContour
          selectedPitchTable = ShakuhachiPitchDatabase.getPitchesWithRegister(effectiveLength)
          analysisReady = true
          _uiState.value =
            _uiState.value.copy(
              durationMs = durationMs,
              notes = noteEvents,
              humanReferenceEvents = humanReferenceEvents,
              pitchContour = evidenceContour,
              spectrogram = result.second,
              audioPreparationReport = audioPreparationReport,
              analysisStage = null,
              audioChannelSelection = audioChannelSelection,
              audioChannelCount = audio.sourceChannels,
              canChangeAudioChannel = importedDraft != null && !durationChanged && generatedEvents == noteEvents,
              isSpectrogramPreparing = false,
              spectrogramGenerationProgress = 1f,
              shakuhachiLength = effectiveLength,
              lengthSelectionMode = requestedLengthMode,
              lengthCandidates = effectiveLengthCandidates,
              lengthIsAmbiguous = effectiveLengthIsAmbiguous,
              generatedSongBpm = importedDraft?.generatedSongBpm ?: ANNOTATION_BPM,
              sourceAudioBpm = importedDraft?.sourceAudioBpm ?: transcription.sourceTempoEstimate?.bpm,
              sourceTempoConfidence =
                importedDraft?.sourceTempoConfidence ?: transcription.sourceTempoEstimate?.confidence,
              isLocalAudioDraft = importedDraft != null,
              draftSourceFingerprint = importedDraft?.sourceFingerprint,
              hasDraftDurationMismatch = durationChanged,
              isPreparing = !playerReady && !playerFailed,
              status =
                when {
                  durationChanged -> "Source duration changed. Existing draft is protected; edits are not saved."
                  playerFailed -> playerFailureMessage ?: "Audio playback is unavailable."
                  else -> null
                },
            )
          updateReadyState()
          if (importedDraft != null && !durationChanged) {
            val generated = reusableDraft?.generatedEvents ?: generatedEvents.map { event -> event.toDraftEvent() }
            val reviewed = reusableDraft?.reviewedEvents ?: noteEvents.map { event -> event.toDraftEvent() }
            activeDraft =
              importedDraft.copy(
                durationMs = durationMs,
                leadingSilenceMs = reusableDraft?.leadingSilenceMs ?: transcription.leadingSilenceMs,
                generatedSongBpm = importedDraft.generatedSongBpm,
                sourceAudioBpm = reusableDraft?.sourceAudioBpm ?: transcription.sourceTempoEstimate?.bpm,
                sourceTempoConfidence =
                  reusableDraft?.sourceTempoConfidence ?: transcription.sourceTempoEstimate?.confidence,
                length = effectiveLength,
                resolvedLength = effectiveLength,
                lengthCandidates = effectiveLengthCandidates,
                lengthIsAmbiguous = effectiveLengthIsAmbiguous,
                generatedEvents = generated,
                reviewedEvents = reviewed,
                pitchContour = reusableDraft?.pitchContour ?: transcription.pitchContour,
                audioPreparationReport = audioPreparationReport,
                audioChannelSelection = audioChannelSelection,
              )
            persistActiveDraft()
          }
          regenerateSoundModelSpectrogram()
        } catch (exception: CancellationException) {
          throw exception
        } catch (exception: Exception) {
          if (generation == loadGeneration) {
            _uiState.value =
              _uiState.value.copy(
                isPreparing = false,
                analysisStage = null,
                isSpectrogramPreparing = false,
                status = exception.message ?: "Could not analyze recording.",
              )
          }
        }
      }
  }

  private fun updateReadyState() {
    if (!playerReady || !analysisReady) return
    val state = _uiState.value
    _uiState.value =
      state.copy(
        isPreparing = false,
        isAudioAvailable = true,
      )
  }

  private fun preparePlayer(
    generation: Long,
    audioPath: String,
  ) {
    val requestGeneration = ++playerRequestGeneration
    playerRequestActive = true
    _uiState.value = _uiState.value.copy(isPreparing = true, isAudioAvailable = false)
    audioPlayer.prepare(
      audioPath = audioPath,
      onPrepared = {
        if (generation != loadGeneration || requestGeneration != playerRequestGeneration) return@prepare
        playerRequestActive = false
        playerReady = true
        playerFailed = false
        updateReadyState()
      },
      onCompleted = {
        val state = _uiState.value
        if (
          generation == loadGeneration &&
          requestGeneration == playerRequestGeneration &&
          state.isPlaying &&
          state.playbackMode.includesAudio
        ) {
          val span = playbackSpan
          if (state.isLoopingSpan && span != null) {
            movePlayhead(span.startMs)
            audioPlayer.play()
          } else {
            finishPlayback()
          }
        }
      },
      onFailure = { message ->
        if (generation == loadGeneration && requestGeneration == playerRequestGeneration) {
          if (_uiState.value.playbackMode.includesAudio) pausePlayback() else audioPlayer.pause()
          playerRequestActive = false
          playerReady = false
          playerFailed = true
          playerFailureMessage = message
          _uiState.value = _uiState.value.copy(isPreparing = false, isAudioAvailable = false, status = message)
        }
      },
    )
  }

  private suspend fun loadAudio(
    path: String,
    channelSelection: AudioChannelSelection,
  ): LoadedAnnotationAudio {
    val loadingContext = currentCoroutineContext()
    var info: AudioStreamInfo? = null
    var accumulator: AudioSampleAccumulator? = null
    audioFileReader.streamAudioFileCancellable(
      path = path,
      onInfo = { streamInfo ->
        info = streamInfo
        accumulator = AudioSampleAccumulator(streamInfo.expectedMonoSampleCount())
      },
      onSamples = { chunk ->
        loadingContext.ensureActive()
        checkNotNull(accumulator) { "Audio decoder emitted samples before stream metadata." }.append(chunk)
      },
      ensureActive = { loadingContext.ensureActive() },
      channelSelection = channelSelection,
    )
    loadingContext.ensureActive()
    val streamInfo = checkNotNull(info) { "Failed to initialize audio decoder." }
    require(streamInfo.sampleRate > 0) { "Failed to initialize audio decoder." }
    val decodedSamples = checkNotNull(accumulator).finish()
    val sourceSampleCount = decodedSamples.sampleCount.toLong()
    val resolvedDuration = decodedSamples.sampleCount * 1000L / streamInfo.sampleRate
    val preparedAudio =
      withContext(Dispatchers.Default) {
        AudioResampler.prepare(
          decodedSamples.samples,
          streamInfo.sampleRate,
          ensureActive = { loadingContext.ensureActive() },
          sampleCount = decodedSamples.sampleCount,
        )
      }
    return LoadedAnnotationAudio(
      samples = preparedAudio.samples,
      sampleCount = preparedAudio.sampleCount,
      sampleRate = preparedAudio.sampleRate,
      durationMs = resolvedDuration,
      sourceSampleCount = sourceSampleCount,
      sourceSampleRate = streamInfo.sampleRate,
      sourceChannels = streamInfo.channels,
    )
  }

  private fun startPositionUpdates() {
    positionJob?.cancel()
    positionJob =
      viewModelScope.launch {
        while (_uiState.value.isPlaying) {
          val state = _uiState.value
          val position = currentSourcePosition(state, MonotonicTime.nowMs())
          val span = playbackSpan
          val playbackEndMs = span?.endMs ?: state.durationMs
          if (position >= playbackEndMs) {
            if (state.isLoopingSpan && span != null) {
              movePlayhead(span.startMs)
            } else {
              finishPlayback(playbackEndMs)
              break
            }
          } else {
            _uiState.value = state.copy(playbackPositionMs = position)
            if (state.playbackMode.includesTone) {
              if (sampleClockTonePlayer == null) {
                playToneAt(position)
              } else {
                schedulePendingToneEvents(position)
              }
            }
          }
          delay(30L)
        }
      }
  }

  private fun currentSourcePosition(
    state: AnnotationUiState,
    nowMs: Long,
  ): Long {
    val position =
      if (state.playbackMode.includesAudio) {
        audioPlayer.currentPositionMs()
      } else {
        sampleClockTonePlayer?.let { player ->
          sampleClockTransport?.currentPositionMs(player.currentSamplePosition())
        } ?: playbackStartPositionMs +
          ((nowMs - playbackStartTimeMs) * state.playbackSpeed.factor.toDouble()).toLong()
      }
    return position
  }

  private fun tonePlaybackEvents(state: AnnotationUiState): List<AnnotationNoteEvent> =
    if (state.playbackMode.includesHumanNotation) state.humanReferenceEvents else state.notes

  private fun scheduleToneTimeline(positionMs: Long) {
    val samplePlayer = sampleClockTonePlayer
    if (samplePlayer == null) {
      scheduledToneEvents = emptyList()
      scheduledToneEventIndex = 0
      currentToneEvent = -1
      playToneAt(positionMs)
      return
    }

    val state = _uiState.value
    if (state.isTranscriptionPreparing) return
    scheduledToneEvents = tonePlaybackEvents(state)
    scheduledToneEventIndex = 0
    scheduledToneGeneration = samplePlayer.beginScheduledPlayback()
    currentToneEvent = -1
    schedulePendingToneEvents(positionMs)
  }

  private fun schedulePendingToneEvents(positionMs: Long) {
    val samplePlayer = sampleClockTonePlayer ?: return
    val state = _uiState.value
    if (state.isTranscriptionPreparing) return
    val transport = sampleClockTransport ?: return
    val baseSample = samplePlayer.currentSamplePosition()
    val position =
      if (state.playbackMode.includesAudio) {
        transport.seek(positionMs, baseSample)
        positionMs
      } else {
        transport.currentPositionMs(baseSample)
      }
    val playbackEndMs = playbackSpan?.endMs ?: state.durationMs

    while (scheduledToneEventIndex < scheduledToneEvents.size) {
      val index = scheduledToneEventIndex
      val event = scheduledToneEvents[index]
      val eventStartMs = maxOf(position, event.startMs)
      val eventEndMs = minOf(playbackEndMs, event.endMs)
      if (eventEndMs <= eventStartMs) {
        scheduledToneEventIndex++
        continue
      }
      val samplePosition = transport.sampleForPosition(eventStartMs, baseSample)
      val eventEndSample = transport.sampleForPosition(eventEndMs, baseSample)
      val note = event.note
      val scheduled =
        if (note == null) {
          samplePlayer.schedule(TonePlaybackEvent.Stop(scheduledToneGeneration, samplePosition))
        } else {
          val pitch =
            selectedPitchTable.firstOrNull { candidate ->
              candidate.note == note.note && candidate.register == note.register
            }
          if (pitch == null) {
            samplePlayer.schedule(TonePlaybackEvent.Stop(scheduledToneGeneration, samplePosition))
          } else {
            samplePlayer.scheduleToneSamples(
              generation = scheduledToneGeneration,
              samplePosition = samplePosition,
              durationSamples = (eventEndSample - samplePosition).coerceAtLeast(1L),
              frequency = pitch.frequency,
              volume = 0.7f,
              repeatArticulation = note.hasRepeatArticulationAfter(scheduledToneEvents.getOrNull(index - 1)?.note),
            )
          }
        }
      if (!scheduled) return
      scheduledToneEventIndex++
    }
  }

  private fun playToneAt(positionMs: Long) {
    val state = _uiState.value
    if (state.isTranscriptionPreparing) return
    val events = tonePlaybackEvents(state)
    val index = events.indexOfFirst { event -> positionMs >= event.startMs && positionMs < event.endMs }
    if (index == currentToneEvent) return
    currentToneEvent = index
    tonePlayer.stopTone()
    if (index < 0) return
    val event = events[index]
    val note = event.note ?: return
    val pitch =
      selectedPitchTable.firstOrNull { candidate -> candidate.note == note.note && candidate.register == note.register }
        ?: return
    tonePlayer.playTone(
      frequency = pitch.frequency,
      durationMs = ((event.endMs - positionMs) / state.playbackSpeed.factor.toDouble()).roundToLong().coerceAtLeast(1L),
      volume = 0.7f,
      repeatArticulation = note.hasRepeatArticulationAfter(events.getOrNull(index - 1)?.note),
    )
  }

  private fun finishPlayback(positionMs: Long = _uiState.value.durationMs) {
    positionJob?.cancel()
    positionJob = null
    playbackSpan = null
    currentToneEvent = -1
    audioPlayer.pause()
    tonePlayer.stopTone()
    _uiState.value =
      _uiState.value.copy(
        isPlaying = false,
        isLoopingSpan = false,
        playbackPositionMs = positionMs,
      )
  }

  private data class PlaybackSpan(
    val startMs: Long,
    val endMs: Long,
  )

  private data class TimelineSnapshot(
    val notes: List<AnnotationNoteEvent>,
    val selectedEventIndex: Int?,
  )

  private data class BundledLengthReview(
    val notes: List<AnnotationNoteEvent>,
    val selectedEventIndex: Int?,
    val pitchContour: List<PitchContourPoint>,
    val sourceAudioBpm: Int?,
    val sourceTempoConfidence: Float?,
  )

  private data class LoadedAnnotationAudio(
    val samples: FloatArray,
    val sampleCount: Int,
    val sampleRate: Int,
    val durationMs: Long,
    val sourceSampleCount: Long,
    val sourceSampleRate: Int,
    val sourceChannels: Int,
  )

  private companion object {
    const val DEFAULT_REVIEW_CONTEXT_MS = 750L
    const val MAX_UNDO_HISTORY = 50
  }
}
