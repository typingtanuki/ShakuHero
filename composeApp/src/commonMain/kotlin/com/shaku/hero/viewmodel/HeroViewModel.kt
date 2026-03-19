package com.shaku.hero.viewmodel

import androidx.lifecycle.ViewModel
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.PitchDetector
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.data.AppPreferences
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.ShakuhachiSongDatabase
import com.shaku.hero.data.SongNotationParser
import com.shaku.hero.data.TimeSignature
import com.shaku.hero.data.notation.NotationPreset
import com.shaku.hero.data.notation.NotationSettings
import com.shaku.hero.data.notation.NoteLayout
import com.shaku.hero.data.notation.ShakuhachiNotation
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import com.shaku.hero.ui.components.HeroSettingsUiState
import com.shaku.hero.ui.components.SongPlaybackUiState
import com.shaku.hero.ui.components.SongSelectionUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Song selection tabs
 */
enum class SongSelectionTab {
  LIST,
  IMPORT_STRING,
  IMPORT_MIDI,
}

/**
 * UI State for Hero Mode
 */
data class HeroUiState(
  val showSongSelection: Boolean = true,
  val showSongPlayback: Boolean = false,
  override val availableSongs: List<ShakuhachiSong> = emptyList(),
  override val selectedSong: ShakuhachiSong? = null,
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
  val statusMessage: String = "Ready to play",
  val showPermissionDialog: Boolean = false,
  val showError: Boolean = false,
  override val bpm: Int = 80,
  override val isDynamic: Boolean = false,
  val isChallengeMode: Boolean = false,
  val countdownSeconds: Int = 0,
  override val isMicrophoneEnabled: Boolean = false,
  override val filters: DifficultyFilters = DifficultyFilters(),
  override val searchQuery: String = "",
  override val noteCorrectDurationProgress: Map<Int, Float> = emptyMap(),
  override val selectedTab: SongSelectionTab = SongSelectionTab.LIST,
  override val songStringInput: String = "",
  override val importedMidiTracks: List<ShakuhachiSong> = emptyList(),
  override val errorTitle: String? = null,
  override val errorMessage: String? = null,
  override val notation: NotationSettings = NotationPreset.Kinko.toSettings(),
  val customNotation: NotationSettings = NotationPreset.Kinko.toSettings(),
) : SongSelectionUiState,
  SongPlaybackUiState,
  HeroSettingsUiState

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
  private val pitchDetector: PitchDetector,
  private val preferences: AppPreferences,
  private val songDatabase: ShakuhachiSongDatabase,
  private val tonePlayer: TonePlayer? = null,
) : ViewModel() {
  private val _uiState = MutableStateFlow(HeroUiState())
  val uiState: StateFlow<HeroUiState> = _uiState.asStateFlow()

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

    processingScope.launch {
      preferences.notation.collectLatest { notation ->
        _uiState.value =
          _uiState.value.copy(
            notation =
              if (notation.layout == NoteLayout.DYNAMIC) {
                notation.copy(layout = NoteLayout.CARD)
              } else {
                notation
              },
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
  }

  fun setBpm(newBpm: Int) {
    _uiState.value = _uiState.value.copy(bpm = newBpm)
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
      preferences.setNotation(targetNotation)
    }
  }

  private suspend fun loadSongs() {
    reloadSongsWithFilters()
  }

  fun selectSong(song: ShakuhachiSong) {
    println("Selecting song: ${song.title}")
    processingScope.launch {
      _uiState.value =
        _uiState.value.copy(
          selectedSong = song,
          showSongSelection = false,
          showSongPlayback = true,
          isPlaying = false,
          songNotes = song.notes,
          currentNoteIndex = 0,
          playbackNoteIndex = 0,
          playAlongNoteIndex = -1,
          totalNotes = song.notes.size,
          noteCorrectDurationProgress = emptyMap(),
        )
      currentNoteIndex = 0
      hasPlayedOnce = false
    }
  }

  fun playSongByMachine() {
    if (isPaused) {
      isPaused = false
    } else if (!hasPlayedOnce) {
      // Starting from beginning or selected note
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
          noteCorrectDurationProgress = emptyMap(),
        )
    }

    hasPlayedOnce = true
    playJob?.cancel()

    playJob =
      processingScope.launch {
        val song = _uiState.value.selectedSong ?: return@launch
        val notes = song.notes
        val msPer16th = 60000.0 / _uiState.value.bpm / 4.0

        _uiState.value = _uiState.value.copy(isPlaying = true)

        for (i in (if (_uiState.value.playbackNoteIndex < 0) 0 else _uiState.value.playbackNoteIndex) until notes.size) {
          val noteWithRegister = notes[i]

          // If we were in the middle of a note/pause, handle progress
          val startNoteProgress =
            if (i == _uiState.value.playbackNoteIndex &&
              !_uiState.value.isPlaybackInPause
            ) {
              _uiState.value.playbackProgress
            } else {
              0f
            }
          val startPauseProgress =
            if (i == _uiState.value.playbackNoteIndex &&
              _uiState.value.isPlaybackInPause
            ) {
              _uiState.value.playbackProgress
            } else {
              0f
            }

          if (startPauseProgress == 0f) {
            currentNoteIndex = i
            _uiState.value =
              _uiState.value.copy(
                currentNoteIndex = i,
                playbackNoteIndex = i,
                isPlaybackInPause = false,
                playbackProgress = startNoteProgress,
              )

            val pitch =
              ShakuhachiPitchDatabase
                .getPitches(_uiState.value.selectedLength, noteWithRegister.register)
                .find { it.note == noteWithRegister.note }

            val noteDurationMs =
              (msPer16th * noteWithRegister.noteDuration).toLong().coerceAtLeast(1L)

            if (pitch != null && tonePlayer != null) {
              tonePlayer.playTone(
                frequency = pitch.frequency,
                durationMs = (noteDurationMs * (1f - startNoteProgress)).toLong(),
                volume = 1.0f,
                atariFrequency = pitch.atariFrequency,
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
            val remainingNoteMs = (noteDurationMs * (1f - startNoteProgress)).toLong()
            while (System.currentTimeMillis() - noteStartTime < remainingNoteMs && _uiState.value.isPlaying) {
              val elapsed = System.currentTimeMillis() - noteStartTime
              _uiState.value =
                _uiState.value.copy(
                  playbackProgress =
                    (startNoteProgress + elapsed.toFloat() / noteDurationMs).coerceAtMost(
                      1f,
                    ),
                )
              delay(16)
            }
            _uiState.value = _uiState.value.copy(playbackProgress = 1f)
            tonePlayer?.stopTone()
          }

          if (noteWithRegister.pauseDuration > 0 && _uiState.value.isPlaying) {
            _uiState.value =
              _uiState.value.copy(isPlaybackInPause = true, playbackProgress = startPauseProgress)
            val pauseDurationMs = (msPer16th * noteWithRegister.pauseDuration).toLong()
            val pauseStartTime = System.currentTimeMillis()
            val remainingPauseMs = (pauseDurationMs * (1f - startPauseProgress)).toLong()

            while (System.currentTimeMillis() - pauseStartTime < remainingPauseMs && _uiState.value.isPlaying) {
              val elapsed = System.currentTimeMillis() - pauseStartTime
              _uiState.value =
                _uiState.value.copy(
                  playbackProgress =
                    (startPauseProgress + elapsed.toFloat() / pauseDurationMs).coerceAtMost(
                      1f,
                    ),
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
          atariFrequency = pitch.atariFrequency,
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

  private suspend fun reloadSongsWithFilters() {
    val allSongs = songDatabase.getAllSongs()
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
      if (audioCapture.startCapture()) {
        _uiState.value =
          _uiState.value.copy(
            isMicrophoneEnabled = true,
            isListening = true,
            playAlongNoteIndex = currentNoteIndex,
            playAlongProgress = 0f,
            isPlayAlongInPause = false,
          )
        startAudioProcessing()
      }
    }
  }

  private fun stopMicrophone() {
    processingScope.launch {
      audioProcessingJob?.cancel()
      audioCapture.stopCapture()
      _uiState.value = _uiState.value.copy(isMicrophoneEnabled = false, isListening = false)
    }
  }

  fun cleanup() {
    stopPlaying()
    // Do not cancel processingScope here as it might be shared or lead to issues if re-entering
    // Instead, just cancel the specific jobs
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

          // In Hero mode, we use playAlongNoteIndex for monitoring
          val currentIndex = state.playAlongNoteIndex

          if (currentIndex < 0 || currentIndex >= notes.size) return@collect

          val currentNote = notes[currentIndex]
          val msPer16th = 60000.0 / state.bpm / 4.0

          if (state.isPlayAlongInPause) {
            // Original flow: progress the note based on pitch match duration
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
                _uiState.value =
                  state.copy(isListening = false, statusMessage = "Play along finished")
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
              val closestResult = ShakuhachiPitchDatabase.findClosestPitch(pitch, length, null)

              if (closestResult != null) {
                _uiState.value =
                  _uiState.value.copy(
                    lastDetectedPitch =
                      ShakuhachiNotation(state.notation)
                        .getNoteLabel(closestResult.pitch.note) to pitch,
                    pitchProximity = closestResult.proximity,
                  )

                // Check if it's the right note
                if (closestResult.pitch.note == currentNote.note && closestResult.proximity > 0.8f) {
                  // Original flow: progress the note based on pitch match duration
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
                        _uiState.value =
                          state.copy(isListening = false, statusMessage = "Play along finished")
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

  fun setSongSelectionTab(tab: SongSelectionTab) {
    _uiState.value = _uiState.value.copy(selectedTab = tab)
  }

  fun setSongStringInput(input: String) {
    _uiState.value = _uiState.value.copy(songStringInput = input)
  }

  fun importSongString() {
    val input = _uiState.value.songStringInput
    if (input.isBlank()) return

    try {
      val notes = SongNotationParser.parseNotation(input)
      if (notes.isEmpty()) {
        showError("Parse Error", "No valid notes found in the input string.")
        return
      }
      val song =
        ShakuhachiSong(
          id = "imported_${System.currentTimeMillis()}",
          title = "Imported Song",
          notes = notes,
          difficulty = MidiShakuConverter.computeSongComplexity(notes),
          timeSignature = TimeSignature.COMMON_TIME,
        )
      selectSong(song)
    } catch (e: Exception) {
      showError("Parse Error", e.message ?: "Failed to parse song string.")
    }
  }

  fun importMidiFile(fileName: String) {
    processingScope.launch {
      try {
        val tracks = songDatabase.getMidiShakuConverter().processFile(fileName)
        if (tracks.isEmpty()) {
          showError("Import Error", "No tracks could be imported from the MIDI file.")
        } else {
          _uiState.value = _uiState.value.copy(importedMidiTracks = tracks)
        }
      } catch (e: Exception) {
        showError("Import Error", e.message ?: "Failed to import MIDI file.")
      }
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
    val song = _uiState.value.selectedSong ?: return ""
    return SongNotationParser.toNotationString(song.notes)
  }

  override fun onCleared() {
    super.onCleared()
    cleanup()
    processingScope.cancel()
  }
}
