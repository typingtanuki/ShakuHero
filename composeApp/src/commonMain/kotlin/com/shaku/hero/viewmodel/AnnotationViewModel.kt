package com.shaku.hero.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shaku.hero.audio.AcousticPitchEstimate
import com.shaku.hero.audio.AnnotationAudioPlayer
import com.shaku.hero.audio.AudioFileTranscriber
import com.shaku.hero.audio.MonotonicTime
import com.shaku.hero.audio.PitchContourPoint
import com.shaku.hero.audio.SpectrogramAnalyzer
import com.shaku.hero.audio.SpectrogramData
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.audio.TranscriptionLengthMode
import com.shaku.hero.data.AudioFileReader
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiPitchWithRegister
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.ShakuhachiSongDatabase
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AnnotationNoteEvent(
  val startMs: Long,
  val endMs: Long,
  val note: ShakuhachiNoteWithRegister?,
  val acousticPitchEstimate: AcousticPitchEstimate? = null,
)

enum class AnnotationPlaybackMode(
  val includesAudio: Boolean,
  val includesGenerated: Boolean,
) {
  AUDIO(true, false),
  GENERATED(false, true),
  BOTH(true, true),
}

data class AnnotationUiState(
  val songs: List<ShakuhachiSong>,
  val selectedSong: ShakuhachiSong?,
  val durationMs: Long = 0L,
  val playbackPositionMs: Long = 0L,
  val isPlaying: Boolean = false,
  val isTranscriptionPreparing: Boolean = false,
  val pendingShakuhachiLength: ShakuhachiLength? = null,
  val isPreparing: Boolean = false,
  val isSpectrogramPreparing: Boolean = false,
  val isAudioAvailable: Boolean = false,
  val playbackMode: AnnotationPlaybackMode = AnnotationPlaybackMode.AUDIO,
  val isAddingBoundary: Boolean = false,
  val notes: List<AnnotationNoteEvent> = emptyList(),
  val pitchContour: List<PitchContourPoint> = emptyList(),
  val spectrogram: SpectrogramData? = null,
  val spectrogramGenerationProgress: Float = 0f,
  val soundModelSpectrograms: List<SpectrogramData>? = null,
  val isSoundModelPreparing: Boolean = false,
  val soundModelGenerationProgress: Float = 0f,
  val soundModelError: String? = null,
  val shakuhachiLength: ShakuhachiLength = ShakuhachiLength.L_1_8,
  val status: String = "Loading annotation recordings…",
)

private val annotationRecordingNamesBySongId =
  mapOf(
    "lament-of-the-storm" to "GOT-Lament-of-the-Storm",
    "shadows-in-the-fog" to "GOT-Shadows-In-The-Fog",
    "sun-warm-embrace" to "GOT-The-Suns-Warm-Embrace",
    "taizan-ha-san-ya" to "Taizan-ha-San-ya",
    "taizan-ha-asuka-reibo" to "Taizan-ha-Asuka-Reibo",
    "taizan-ha-taki-ochi" to "Taizan-ha-Taki-Ochi",
  )

private val taizanHaAnnotationSongs =
  listOf(
    ShakuhachiSong(
      id = "taizan-ha-san-ya",
      title = "San-ya (Taizan-ha)",
      notes = emptyList(),
      catalog = "Taizan-ha",
      school = "Taizan-ha",
    ),
    ShakuhachiSong(
      id = "taizan-ha-asuka-reibo",
      title = "Asuka Reibo (Taizan-ha)",
      notes = emptyList(),
      catalog = "Taizan-ha",
      school = "Taizan-ha",
    ),
    ShakuhachiSong(
      id = "taizan-ha-taki-ochi",
      title = "Taki Ochi (Taizan-ha)",
      notes = emptyList(),
      catalog = "Taizan-ha",
      school = "Taizan-ha",
    ),
  )

internal fun annotationSongsFor(availableSongs: List<ShakuhachiSong>): List<ShakuhachiSong> =
  availableSongs.filter { song -> song.id in annotationRecordingNamesBySongId } + taizanHaAnnotationSongs

internal const val ANNOTATION_BPM = 80
internal const val ANNOTATION_TIMELINE_ROW_DURATION_MS = 12_000L

class AnnotationViewModel(
  songDatabase: ShakuhachiSongDatabase,
  private val audioPlayer: AnnotationAudioPlayer,
  private val audioFileReader: AudioFileReader,
  private val tonePlayer: TonePlayer,
) : ViewModel() {
  private val annotationSongs = annotationSongsFor(songDatabase.getAllSongs())
  private val _uiState = MutableStateFlow(AnnotationUiState(annotationSongs, annotationSongs.firstOrNull()))
  val uiState: StateFlow<AnnotationUiState> = _uiState.asStateFlow()

  private var analysisJob: Job? = null
  private var positionJob: Job? = null
  private var soundModelJob: Job? = null
  private var loadGeneration = 0L
  private var soundModelGeneration = 0L
  private var playerReady = false
  private var playerRequestActive = false
  private var analysisReady = false
  private var playerFailed = false
  private var playerFailureMessage: String? = null
  private var currentToneEvent = -1
  private var playerRequestGeneration = 0L
  private var playbackStartPositionMs = 0L
  private var playbackStartTimeMs = 0L
  private var selectedPitchTable: List<ShakuhachiPitchWithRegister> = emptyList()
  private var lengthTranscriptionJob: Job? = null
  private var lengthTranscriptionGeneration = 0L
  private var manuallySelectedLength: ShakuhachiLength? = null
  private var loadedAudio: LoadedAnnotationAudio? = null

  init {
    annotationSongs.firstOrNull()?.let(::loadSong)
  }

  fun selectSong(song: ShakuhachiSong) {
    if (song !in annotationSongs || song == _uiState.value.selectedSong) return
    stopPlayback()
    audioPlayer.stop()
    loadSong(song)
  }

  fun setShakuhachiLength(length: ShakuhachiLength) {
    val state = _uiState.value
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
          status = readyStatus(length),
        )
      if (state.isPlaying && state.playbackMode.includesGenerated) playGeneratedNoteAt(state.playbackPositionMs)
      return
    }

    val audio = loadedAudio
    if (audio == null) {
      manuallySelectedLength = length
      selectedPitchTable = ShakuhachiPitchDatabase.getPitchesWithRegister(length)
      _uiState.value = state.copy(shakuhachiLength = length)
      return
    }

    currentToneEvent = -1
    tonePlayer.stopTone()
    _uiState.value =
      state.copy(
        isTranscriptionPreparing = true,
        pendingShakuhachiLength = length,
        status = "Transcribing at ${length.value} shaku…",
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
          val updatedState =
            _uiState.value.copy(
              notes = noteEvents,
              pitchContour = transcription.pitchContour,
              shakuhachiLength = transcription.length,
              isTranscriptionPreparing = false,
              pendingShakuhachiLength = null,
              status = readyStatus(transcription.length),
            )
          _uiState.value = updatedState
          regenerateSoundModelSpectrogram()
          if (updatedState.isPlaying && updatedState.playbackMode.includesGenerated) {
            playGeneratedNoteAt(updatedState.playbackPositionMs)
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
            if (currentState.isPlaying && currentState.playbackMode.includesGenerated) {
              playGeneratedNoteAt(currentState.playbackPositionMs)
            }
          }
        }
      }
  }

  fun onScreenEntered() {
    val song = _uiState.value.selectedSong ?: return
    if (!playerReady && !playerRequestActive && !playerFailed) {
      val recordingName = annotationRecordingNamesBySongId[song.id] ?: return
      preparePlayer(loadGeneration, recordingName)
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
    val currentState = _uiState.value
    if (currentState.isTranscriptionPreparing) {
      _uiState.value =
        currentState.copy(
          isTranscriptionPreparing = false,
          pendingShakuhachiLength = null,
        )
    }
  }

  fun togglePlayback() {
    if (_uiState.value.isPlaying) pausePlayback() else startPlayback()
  }

  fun startPlayback() {
    val state = _uiState.value
    if (state.selectedSong == null || state.durationMs <= 0L || state.isTranscriptionPreparing) return
    if (state.playbackMode.includesAudio && (state.isPreparing || !state.isAudioAvailable || !playerReady)) return
    if (state.playbackMode.includesGenerated && state.notes.isEmpty()) return
    playbackStartPositionMs = state.playbackPositionMs
    playbackStartTimeMs = MonotonicTime.nowMs()
    if (state.playbackMode.includesAudio) audioPlayer.play()
    _uiState.value = state.copy(isPlaying = true, status = "Playing ${state.selectedSong.title}.")
    startPositionUpdates()
    if (state.playbackMode.includesGenerated) playGeneratedNoteAt(state.playbackPositionMs)
  }

  fun pausePlayback() {
    audioPlayer.pause()
    positionJob?.cancel()
    positionJob = null
    currentToneEvent = -1
    tonePlayer.stopTone()
    _uiState.value = _uiState.value.copy(isPlaying = false, status = "Playback paused.")
  }

  fun stopPlayback() {
    pausePlayback()
    audioPlayer.seekTo(0L)
    _uiState.value = _uiState.value.copy(playbackPositionMs = 0L, status = "Playback stopped.")
  }

  fun seekTo(positionMs: Long) {
    val state = _uiState.value
    val position = positionMs.coerceIn(0L, state.durationMs)
    audioPlayer.seekTo(position)
    playbackStartPositionMs = position
    playbackStartTimeMs = MonotonicTime.nowMs()
    currentToneEvent = -1
    tonePlayer.stopTone()
    _uiState.value = state.copy(playbackPositionMs = position)
    if (state.isPlaying && state.playbackMode.includesGenerated) playGeneratedNoteAt(position)
  }

  fun setPlaybackMode(mode: AnnotationPlaybackMode) {
    val state = _uiState.value
    if (state.playbackMode == mode) return
    if (state.isPlaying) {
      if (mode.includesAudio) {
        if (!state.isAudioAvailable || !playerReady) {
          pausePlayback()
        } else {
          audioPlayer.seekTo(state.playbackPositionMs)
          audioPlayer.play()
        }
      } else {
        audioPlayer.pause()
      }
      playbackStartPositionMs = state.playbackPositionMs
      playbackStartTimeMs = MonotonicTime.nowMs()
      currentToneEvent = -1
      tonePlayer.stopTone()
    }
    _uiState.value = _uiState.value.copy(playbackMode = mode)
    val updatedState = _uiState.value
    if (updatedState.isPlaying && mode.includesGenerated) playGeneratedNoteAt(updatedState.playbackPositionMs)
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
    val song = state.selectedSong ?: return "Select a recording before loading annotations."
    if (document.songId != song.id) return "These annotations are for a different recording."
    if (document.durationMs != state.durationMs) return "The annotation duration does not match this recording."
    if (state.isTranscriptionPreparing) return "Wait for transcription to finish before loading annotations."
    if (state.isPlaying) pausePlayback()
    manuallySelectedLength = document.shakuhachiLength
    selectedPitchTable = ShakuhachiPitchDatabase.getPitchesWithRegister(document.shakuhachiLength)
    _uiState.value =
      _uiState.value.copy(
        notes = document.events,
        shakuhachiLength = document.shakuhachiLength,
        pendingShakuhachiLength = null,
        isAddingBoundary = false,
        status = "Annotations loaded.",
      )
    currentToneEvent = -1
    regenerateSoundModelSpectrogram()
    return null
  }

  fun setAddingBoundary(enabled: Boolean) {
    _uiState.value = _uiState.value.copy(isAddingBoundary = enabled)
  }

  fun addBoundary(positionMs: Long): Boolean {
    val state = _uiState.value
    val edited = AnnotationTimelineEditor.split(state.notes, positionMs)
    if (edited === state.notes) return false
    _uiState.value = state.copy(notes = edited, isAddingBoundary = false)
    currentToneEvent = -1
    regenerateSoundModelSpectrogram()
    return true
  }

  fun removeBoundary(boundaryIndex: Int): Boolean {
    val state = _uiState.value
    val edited = AnnotationTimelineEditor.mergeAtBoundary(state.notes, boundaryIndex)
    if (edited === state.notes) return false
    _uiState.value = state.copy(notes = edited)
    currentToneEvent = -1
    regenerateSoundModelSpectrogram()
    return true
  }

  fun deleteNote(eventIndex: Int) {
    val state = _uiState.value
    val edited = AnnotationTimelineEditor.deleteNote(state.notes, eventIndex, ANNOTATION_BPM)
    if (edited === state.notes) return
    _uiState.value = state.copy(notes = edited)
    currentToneEvent = -1
    regenerateSoundModelSpectrogram()
  }

  fun changeNote(
    eventIndex: Int,
    note: ShakuhachiNote,
    register: ShakuhachiRegister,
  ) {
    val state = _uiState.value
    val edited = AnnotationTimelineEditor.changeNote(state.notes, eventIndex, note, register)
    if (edited === state.notes) return
    _uiState.value = state.copy(notes = edited)
    currentToneEvent = -1
    regenerateSoundModelSpectrogram()
  }

  fun shiftNoteStart(
    eventIndex: Int,
    direction: Int,
  ): Boolean {
    val state = _uiState.value
    val edited = AnnotationTimelineEditor.shiftStart(state.notes, eventIndex, direction)
    if (edited === state.notes) return false
    _uiState.value = state.copy(notes = edited)
    currentToneEvent = -1
    regenerateSoundModelSpectrogram()
    return true
  }

  fun shiftNoteEnd(
    eventIndex: Int,
    direction: Int,
  ): Boolean {
    val state = _uiState.value
    val edited = AnnotationTimelineEditor.shiftEnd(state.notes, eventIndex, direction, state.durationMs)
    if (edited === state.notes) return false
    _uiState.value = state.copy(notes = edited)
    currentToneEvent = -1
    regenerateSoundModelSpectrogram()
    return true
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

  private fun regenerateSoundModelSpectrogram() {
    val state = _uiState.value
    if (state.durationMs <= 0L || selectedPitchTable.isEmpty()) return
    val generation = ++soundModelGeneration
    soundModelJob?.cancel()
    val events = state.notes
    val pitches = selectedPitchTable
    val durationMs = state.durationMs
    _uiState.value =
      state.copy(
        soundModelSpectrograms = null,
        isSoundModelPreparing = true,
        soundModelGenerationProgress = 0f,
        soundModelError = null,
      )
    soundModelJob =
      viewModelScope.launch {
        val context = currentCoroutineContext()
        try {
          val rows =
            withContext(Dispatchers.Default) {
              AnnotationSoundModelRenderer.renderRows(
                events = events,
                pitches = pitches,
                durationMs = durationMs,
                rowDurationMs = ANNOTATION_TIMELINE_ROW_DURATION_MS,
                ensureActive = { context.ensureActive() },
                onProgress = { progress ->
                  if (generation == soundModelGeneration) {
                    _uiState.value =
                      _uiState.value.copy(
                        soundModelGenerationProgress = progress.coerceIn(0f, 1f),
                      )
                  }
                },
              )
            }
          if (generation == soundModelGeneration) {
            _uiState.value =
              _uiState.value.copy(
                soundModelSpectrograms = rows,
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
                soundModelError = exception.message ?: "Could not render sound-model spectrogram.",
              )
          }
        }
      }
  }

  private fun loadSong(song: ShakuhachiSong) {
    lengthTranscriptionGeneration++
    lengthTranscriptionJob?.cancel()
    lengthTranscriptionJob = null
    loadedAudio = null
    val generation = ++loadGeneration
    soundModelGeneration++
    soundModelJob?.cancel()
    playerReady = false
    analysisReady = false
    playerFailed = false
    playerFailureMessage = null
    selectedPitchTable = emptyList()
    _uiState.value =
      AnnotationUiState(
        songs = annotationSongs,
        selectedSong = song,
        isPreparing = true,
        isSpectrogramPreparing = true,
        shakuhachiLength = manuallySelectedLength ?: ShakuhachiLength.L_1_8,
        status = "Analyzing ${song.title}…",
      )
    val forcedLength = manuallySelectedLength
    val recordingName = annotationRecordingNamesBySongId[song.id] ?: return
    preparePlayer(generation, recordingName)
    analysisJob?.cancel()
    analysisJob =
      viewModelScope.launch {
        try {
          val audio = withContext(Dispatchers.IO) { loadAudio("annotation-audio://$recordingName.wav") }
          val result =
            coroutineScope {
              val transcription =
                async(Dispatchers.Default) {
                  AudioFileTranscriber(audioFileReader).transcribeSamples(
                    audioSamples = audio.samples,
                    sampleRate = audio.sampleRate,
                    preferredLength = forcedLength ?: ShakuhachiLength.L_1_8,
                    bpmOverride = ANNOTATION_BPM,
                    lengthSelectionMode =
                      if (forcedLength == null) {
                        TranscriptionLengthMode.AUTOMATIC
                      } else {
                        TranscriptionLengthMode.KNOWN_LENGTH
                      },
                  )
                }
              val spectrogram =
                async(Dispatchers.Default) {
                  SpectrogramAnalyzer.analyze(audio.samples, audio.sampleRate) { progress ->
                    if (generation == loadGeneration) {
                      _uiState.value =
                        _uiState.value.copy(
                          spectrogramGenerationProgress = progress.coerceIn(0f, 1f),
                          isSpectrogramPreparing = progress < 1f,
                        )
                    }
                  }
                }
              transcription.await() to spectrogram.await()
            }
          if (generation != loadGeneration) return@launch
          loadedAudio = audio
          val transcription = result.first
          val durationMs = audio.durationMs
          selectedPitchTable = ShakuhachiPitchDatabase.getPitchesWithRegister(transcription.length)
          val noteEvents =
            AnnotationTimelineEditor.fromTranscription(
              notes = transcription.notes,
              bpm = transcription.bpm,
              durationMs = durationMs,
              leadingSilenceMs = transcription.leadingSilenceMs,
              notePitchEstimates = transcription.notePitchEstimates,
            )
          analysisReady = true
          _uiState.value =
            _uiState.value.copy(
              durationMs = durationMs,
              notes = noteEvents,
              pitchContour = transcription.pitchContour,
              spectrogram = result.second,
              isSpectrogramPreparing = false,
              spectrogramGenerationProgress = 1f,
              shakuhachiLength = transcription.length,
              isPreparing = !playerReady && !playerFailed,
              status =
                when {
                  playerReady -> "Ready · ${transcription.length.value} shaku · $ANNOTATION_BPM BPM."
                  playerFailed -> playerFailureMessage ?: "Audio playback is unavailable."
                  else -> "Preparing audio player…"
                },
            )
          updateReadyState(durationMs)
          regenerateSoundModelSpectrogram()
        } catch (exception: Exception) {
          if (generation == loadGeneration) {
            _uiState.value =
              _uiState.value.copy(
                isPreparing = false,
                isSpectrogramPreparing = false,
                status = exception.message ?: "Could not analyze recording.",
              )
          }
        }
      }
  }

  private fun updateReadyState(playerDurationMs: Long) {
    if (!playerReady || !analysisReady) return
    val state = _uiState.value
    _uiState.value =
      state.copy(
        isPreparing = false,
        isAudioAvailable = true,
        status = if (state.isTranscriptionPreparing) state.status else readyStatus(state.shakuhachiLength),
      )
  }

  private fun readyStatus(length: ShakuhachiLength): String =
    when {
      playerReady -> "Ready · ${length.value} shaku · $ANNOTATION_BPM BPM."
      playerFailed -> playerFailureMessage ?: "Audio playback is unavailable."
      else -> "Preparing audio player…"
    }

  private fun preparePlayer(
    generation: Long,
    recordingName: String,
  ) {
    val requestGeneration = ++playerRequestGeneration
    playerRequestActive = true
    _uiState.value = _uiState.value.copy(isPreparing = true, isAudioAvailable = false, status = "Preparing audio player…")
    audioPlayer.prepare(
      recordingName = recordingName,
      onPrepared = { durationMs ->
        if (generation != loadGeneration || requestGeneration != playerRequestGeneration) return@prepare
        playerRequestActive = false
        playerReady = true
        playerFailed = false
        updateReadyState(durationMs)
      },
      onCompleted = {
        val state = _uiState.value
        if (
          generation == loadGeneration &&
          requestGeneration == playerRequestGeneration &&
          state.isPlaying &&
          state.playbackMode.includesAudio
        ) {
          finishPlayback()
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

  private suspend fun loadAudio(path: String): LoadedAnnotationAudio {
    var sampleRate = 0
    var durationMs: Long? = null
    var sampleCount = 0
    var samples = FloatArray(0)
    audioFileReader.streamAudioFile(
      path = path,
      onInfo = { info ->
        sampleRate = info.sampleRate
        durationMs = info.durationMs
        val expectedSamples = info.durationMs?.let { (it * info.sampleRate / 1000L).toInt() } ?: 0
        if (expectedSamples > 0) samples = FloatArray(expectedSamples)
      },
      onSamples = { chunk ->
        val required = sampleCount + chunk.size
        if (required > samples.size) {
          var capacity = samples.size.coerceAtLeast(4096)
          while (capacity < required) capacity *= 2
          samples = samples.copyOf(capacity)
        }
        chunk.copyInto(samples, sampleCount)
        sampleCount = required
      },
    )
    require(sampleRate > 0) { "Failed to decode bundled annotation audio." }
    val preciseSamples = if (sampleCount == samples.size) samples else samples.copyOf(sampleCount)
    val resolvedDuration = durationMs ?: preciseSamples.size * 1000L / sampleRate
    return LoadedAnnotationAudio(preciseSamples, sampleRate, resolvedDuration)
  }

  private fun startPositionUpdates() {
    positionJob?.cancel()
    positionJob =
      viewModelScope.launch {
        while (_uiState.value.isPlaying) {
          val state = _uiState.value
          val rawPosition =
            if (state.playbackMode.includesAudio) {
              audioPlayer.currentPositionMs()
            } else {
              playbackStartPositionMs + (MonotonicTime.nowMs() - playbackStartTimeMs)
            }
          val position = rawPosition.coerceIn(0L, state.durationMs)
          _uiState.value = state.copy(playbackPositionMs = position)
          if (state.playbackMode.includesGenerated) playGeneratedNoteAt(position)
          if (position >= state.durationMs) {
            finishPlayback()
            break
          }
          delay(30L)
        }
      }
  }

  private fun playGeneratedNoteAt(positionMs: Long) {
    val state = _uiState.value
    if (state.isTranscriptionPreparing) return
    val index = state.notes.indexOfFirst { event -> positionMs >= event.startMs && positionMs < event.endMs }
    if (index == currentToneEvent) return
    currentToneEvent = index
    tonePlayer.stopTone()
    if (index < 0) return
    val event = state.notes[index]
    val note = event.note ?: return
    val pitch =
      selectedPitchTable.firstOrNull { candidate -> candidate.note == note.note && candidate.register == note.register }
        ?: return
    tonePlayer.playTone(
      frequency = pitch.frequency,
      durationMs = (event.endMs - positionMs).coerceAtLeast(1L),
      volume = 0.7f,
    )
  }

  private fun finishPlayback() {
    positionJob?.cancel()
    positionJob = null
    currentToneEvent = -1
    audioPlayer.pause()
    tonePlayer.stopTone()
    _uiState.value =
      _uiState.value.copy(
        isPlaying = false,
        playbackPositionMs = _uiState.value.durationMs,
        status = "Playback finished.",
      )
  }

  private data class LoadedAnnotationAudio(
    val samples: FloatArray,
    val sampleRate: Int,
    val durationMs: Long,
  )
}
