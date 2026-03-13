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
  val playbackNoteIndex: Int = -1,
  val playbackProgress: Float = 0f,
  val isPlaybackInPause: Boolean = false,
  val playAlongNoteIndex: Int = -1,
  val playAlongProgress: Float = 0f,
  val isPlayAlongInPause: Boolean = false,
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
  val searchQuery: String = "",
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
  private var hasPlayedOnce: Boolean = false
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
          playbackNoteIndex = 0, // Set to 0 to show first note fingering by default
          playAlongNoteIndex = -1,
          totalNotes = song.notes.size,
        )
      currentNoteIndex = 0
      hasPlayedOnce = false
    }
  }

  fun playSongByMachine() {
    if (isPaused) {
      isPaused = false
    } else if (!hasPlayedOnce) {
      // Keep currentNoteIndex if user clicked a note before playing
      _uiState.value =
        _uiState.value.copy(
          playbackNoteIndex = currentNoteIndex,
          playbackProgress = 0f,
          isPlaybackInPause = false,
        )
    } else {
      currentNoteIndex = 0
      _uiState.value =
        _uiState.value.copy(
          playbackNoteIndex = 0,
          playbackProgress = 0f,
          isPlaybackInPause = false,
        )
    }

    hasPlayedOnce = true
    playJob?.cancel()
    playJob =
      processingScope.launch {
        val song = _uiState.value.selectedSong ?: return@launch
        val notes = song.notes
        val length = _uiState.value.selectedLength
        val msPer16th = 60000.0 / _uiState.value.bpm / 4.0

        for (i in currentNoteIndex until notes.size) {
          val noteWithRegister = notes[i]
          currentNoteIndex = i
          _uiState.value =
            _uiState.value.copy(
              currentNoteIndex = i,
              playbackNoteIndex = i,
              isPlaying = true,
              isPlaybackInPause = false,
              playbackProgress = 0f,
            )

          val pitch =
            ShakuhachiPitchDatabase
              .getPitches(length, noteWithRegister.register)
              .find { it.note == noteWithRegister.note }

          val noteDurationMs = (msPer16th * noteWithRegister.noteDuration).toLong().coerceAtLeast(1L)

          if (pitch != null && tonePlayer != null) {
            tonePlayer.playTone(
              frequency = pitch.frequency,
              durationMs = noteDurationMs,
              volume = 1.0f,
              attackStrength = noteWithRegister.attackStrength,
              releaseStrength = noteWithRegister.releaseStrength,
              vibrato = noteWithRegister.vibrato,
              tremolo = noteWithRegister.tremolo,
              pitchBend = noteWithRegister.pitchBend,
              decay = noteWithRegister.decay,
              expression = noteWithRegister.expression,
              brightness = noteWithRegister.brightness,
              aftertouch = noteWithRegister.aftertouch,
              portamento = noteWithRegister.portamento,
            )
          }

          // Progress update for note
          val noteStartTime = System.currentTimeMillis()
          while (System.currentTimeMillis() - noteStartTime < noteDurationMs) {
            val elapsed = System.currentTimeMillis() - noteStartTime
            _uiState.value =
              _uiState.value.copy(
                playbackProgress = (elapsed.toFloat() / noteDurationMs).coerceAtMost(1f),
              )
            delay(16)
          }
          _uiState.value = _uiState.value.copy(playbackProgress = 1f)
          tonePlayer?.stopTone()

          if (noteWithRegister.pauseDuration > 0) {
            _uiState.value = _uiState.value.copy(isPlaybackInPause = true, playbackProgress = 0f)
            val pauseDurationMs = (msPer16th * noteWithRegister.pauseDuration).toLong()
            val pauseStartTime = System.currentTimeMillis()
            while (System.currentTimeMillis() - pauseStartTime < pauseDurationMs) {
              val elapsed = System.currentTimeMillis() - pauseStartTime
              _uiState.value =
                _uiState.value.copy(
                  playbackProgress = (elapsed.toFloat() / pauseDurationMs).coerceAtMost(1f),
                )
              delay(16)
            }
            _uiState.value = _uiState.value.copy(playbackProgress = 1f)
          }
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
          playbackNoteIndex = 0, // Keep first note fingering shown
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
    processingScope.launch {
      playJob?.cancel()
      isPaused = true
      _uiState.value = _uiState.value.copy(isPlaying = false)
      tonePlayer?.stopTone()
    }
  }

  fun onNoteClicked(index: Int) {
    processingScope.launch {
      if (_uiState.value.isPlaying) {
        pausePlaying()
      }

      val song = _uiState.value.selectedSong ?: return@launch
      val notes = song.notes
      val note = notes.getOrNull(index) ?: return@launch

      currentNoteIndex = index
      _uiState.value =
        _uiState.value.copy(
          currentNoteIndex = index,
          playbackNoteIndex = index,
          playAlongNoteIndex = index,
          playbackProgress = 0f,
          playAlongProgress = 0f,
          isPlaybackInPause = false,
          isPlayAlongInPause = false,
        )

      val length = _uiState.value.selectedLength
      val pitch =
        ShakuhachiPitchDatabase
          .getPitches(length, note.register)
          .find { it.note == note.note }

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
          tremolo = note.tremolo,
          pitchBend = note.pitchBend,
          decay = note.decay,
          expression = note.expression,
          brightness = note.brightness,
          aftertouch = note.aftertouch,
          portamento = note.portamento,
        )
      }
    }
  }

  fun setSearchQuery(query: String) {
    _uiState.value = _uiState.value.copy(searchQuery = query)
    processingScope.launch { reloadSongsWithFilters() }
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
    val query = _uiState.value.searchQuery.lowercase()
    val filteredSongs =
      allSongs.filter { song ->
        val matchesFilters = !shouldFilterSong(song.notes, currentFilters)
        val matchesSearch = query.isEmpty() || song.title.lowercase().contains(query)
        matchesFilters && matchesSearch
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

  fun setLength(length: ShakuhachiLength) {
    _uiState.value = _uiState.value.copy(selectedLength = length)
  }

  fun toggleMicrophone() {
    processingScope.launch {
      val newState = !_uiState.value.isMicrophoneEnabled
      _uiState.value = _uiState.value.copy(isMicrophoneEnabled = newState)

      if (newState) {
        if (audioCapture.startCapture()) {
          _uiState.value =
            _uiState.value.copy(
              isListening = true,
              playAlongNoteIndex = currentNoteIndex,
              playAlongProgress = 0f,
              isPlayAlongInPause = false,
            )
          startAudioProcessing()
        }
      } else {
        audioProcessingJob?.cancel()
        audioCapture.stopCapture()
        _uiState.value = _uiState.value.copy(isListening = false)
      }
    }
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
    var lastProcessTime = System.currentTimeMillis()
    audioProcessingJob =
      processingScope.launch {
        audioCapture.audioSamples.collect { sample ->
          val now = System.currentTimeMillis()
          val dt = now - lastProcessTime
          lastProcessTime = now

          val result = pitchDetector.detectPitch(sample.samples, sample.sampleRate)
          val pitch = result.pitch

          val state = _uiState.value
          val notes = state.songNotes
          val currentIndex = state.playAlongNoteIndex
          if (currentIndex < 0 || currentIndex >= notes.size) return@collect

          val currentNote = notes[currentIndex]
          val msPer16th = 60000.0 / state.bpm / 4.0

          if (state.isPlayAlongInPause) {
            // In pause, just progress with time
            val pauseDurationMs = (msPer16th * currentNote.pauseDuration).toLong()
            val currentProgressMs = (state.playAlongProgress * pauseDurationMs).toLong()
            val newProgressMs = currentProgressMs + dt

            if (newProgressMs >= pauseDurationMs) {
              val nextIndex = currentIndex + 1
              if (nextIndex < notes.size) {
                _uiState.value =
                  state.copy(
                    playAlongNoteIndex = nextIndex,
                    playAlongProgress = 0f,
                    isPlayAlongInPause = false,
                  )
              } else {
                _uiState.value = state.copy(isListening = false, statusMessage = "Play along finished")
                audioCapture.stopCapture()
                audioProcessingJob?.cancel()
              }
            } else {
              _uiState.value =
                state.copy(
                  playAlongProgress = newProgressMs.toFloat() / pauseDurationMs,
                )
            }
          } else {
            // Checking for pitch
            if (pitch != null && result.confidence > 0.5f) {
              val length = state.selectedLength
              val register = state.selectedRegister
              val closestResult = ShakuhachiPitchDatabase.findClosestPitch(pitch, length, register)

              if (closestResult != null) {
                val (closestPitch, proximity) = closestResult
                _uiState.value =
                  _uiState.value.copy(
                    lastDetectedPitch = closestPitch.note.label to pitch,
                    pitchProximity = proximity,
                  )

                // Check if it's the right note
                if (closestPitch.note == currentNote.note && proximity > 0.8f) {
                  val noteDurationMs = (msPer16th * currentNote.noteDuration).toLong()
                  val currentProgressMs = (state.playAlongProgress * noteDurationMs).toLong()
                  val newProgressMs = currentProgressMs + dt

                  if (newProgressMs >= noteDurationMs) {
                    if (currentNote.pauseDuration > 0) {
                      _uiState.value =
                        _uiState.value.copy(
                          isPlayAlongInPause = true,
                          playAlongProgress = 0f,
                        )
                    } else {
                      val nextIndex = currentIndex + 1
                      if (nextIndex < notes.size) {
                        _uiState.value =
                          _uiState.value.copy(
                            playAlongNoteIndex = nextIndex,
                            playAlongProgress = 0f,
                          )
                      } else {
                        _uiState.value = _uiState.value.copy(isListening = false, statusMessage = "Play along finished")
                        audioCapture.stopCapture()
                        audioProcessingJob?.cancel()
                      }
                    }
                  } else {
                    _uiState.value =
                      _uiState.value.copy(
                        playAlongProgress = newProgressMs.toFloat() / noteDurationMs,
                      )
                  }
                }
              }
            }
          }
        }
      }
  }
}
