package com.shaku.hero.viewmodel

import androidx.lifecycle.ViewModel
import com.shaku.hero.audio.FluteTranscriptionEngine
import com.shaku.hero.data.AppPreferences
import com.shaku.hero.data.AudioFileReader
import com.shaku.hero.data.AudioStreamInfo
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.NameUtils
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.SongNotationParser
import com.shaku.hero.data.TimeSignature
import com.shaku.hero.data.notation.NotationPreset
import com.shaku.hero.data.notation.NotationSettings
import com.shaku.hero.data.notation.NoteLayout
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import com.shaku.hero.ui.components.SongPlaybackUiState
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
import kotlin.math.max

data class FluteTranscriptionUiState(
  override val selectedSong: ShakuhachiSong? = null,
  override val songNotes: List<ShakuhachiNoteWithRegister> = emptyList(),
  override val currentNoteIndex: Int = 0,
  override val playbackNoteIndex: Int = -1,
  override val playbackProgress: Float = 0f,
  override val isPlaybackInPause: Boolean = false,
  override val playAlongNoteIndex: Int = -1,
  override val playAlongProgress: Float = 0f,
  override val isPlayAlongInPause: Boolean = false,
  override val isPlaying: Boolean = false,
  override val isListening: Boolean = false,
  override val isMicrophoneEnabled: Boolean = false,
  override val isDynamic: Boolean = true,
  override val notation: NotationSettings = NotationPreset.Kinko.toSettings(),
  override val lastDetectedPitch: Pair<String, Float>? = null,
  override val pitchProximity: Float = 0f,
  override val noteCorrectDurationProgress: Map<Int, Float> = emptyMap(),
  override val selectedLength: ShakuhachiLength = ShakuhachiLength.L_1_8,
  override val totalNotes: Int = 0,
  override val countdownSeconds: Int = 0,
  override val leadInUnits: Int = 16,
  val bpm: Int = 80,
  val isProcessing: Boolean = false,
  val processingProgress: Float = 0f,
  val statusMessage: String = "Load a WAV or MP3 recording to transcribe.",
  val errorTitle: String? = null,
  val errorMessage: String? = null,
  val selectedFileName: String? = null,
) : SongPlaybackUiState

class FluteTranscriptionViewModel(
  private val preferences: AppPreferences,
) : ViewModel() {
  private val _uiState = MutableStateFlow(FluteTranscriptionUiState())
  val uiState: StateFlow<FluteTranscriptionUiState> = _uiState.asStateFlow()

  private val transcriptionEngine = FluteTranscriptionEngine()
  private val processingScope = CoroutineScope(Dispatchers.Default)
  private var playJob: Job? = null
  private var isPaused: Boolean = false
  private var hasPlayedOnce: Boolean = false
  private var currentNoteIndex: Int = 0

  init {
    processingScope.launch {
      preferences.shakuhachiLength.collectLatest { length ->
        _uiState.value = _uiState.value.copy(selectedLength = length)
      }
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
  }

  fun setLength(length: ShakuhachiLength) {
    processingScope.launch {
      preferences.setShakuhachiLength(length)
    }
  }

  fun setBpm(bpm: Int) {
    _uiState.value = _uiState.value.copy(bpm = bpm)
  }

  fun importAudioFile(path: String) {
    val fileName =
      path.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.')
    val title = NameUtils.cleanName(fileName) ?: fileName

    _uiState.value =
      _uiState.value.copy(
        isProcessing = true,
        processingProgress = 0f,
        statusMessage = "Transcribing recording...",
        selectedFileName = fileName,
      )

    processingScope.launch {
      try {
        var streamInfo: AudioStreamInfo? = null
        var session: FluteTranscriptionEngine.TranscriptionSession? = null
        var processedSamples = 0L

        AudioFileReader.streamAudioFile(
          path = path,
          onInfo = { info ->
            streamInfo = info
            session =
              transcriptionEngine.createSession(
                config =
                  FluteTranscriptionEngine.TranscriptionConfig(
                    length = _uiState.value.selectedLength,
                    bpm = _uiState.value.bpm,
                  ),
                sampleRate = info.sampleRate,
                totalDurationMs = info.durationMs,
              )
            _uiState.value = _uiState.value.copy(processingProgress = 0f)
          },
          onSamples = { chunk ->
            val currentSession = session ?: return@streamAudioFile
            currentSession.addSamples(chunk)
            processedSamples += chunk.size.toLong()

            val info = streamInfo ?: return@streamAudioFile
            val durationMs = info.durationMs
            if (durationMs != null && durationMs > 0) {
              val processedMs =
                processedSamples * 1000L / info.sampleRate.toLong()
              val progress =
                (processedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 0.99f)
              _uiState.value = _uiState.value.copy(processingProgress = progress)
            }
          },
        )

        val finalSession =
          session ?: throw IllegalArgumentException("Failed to initialize audio decoder.")
        val notes = finalSession.finish()

        if (notes.isEmpty()) {
          showError("Transcription Error", "No notes detected in the recording.")
          return@launch
        }

        val song =
          ShakuhachiSong(
            id = "recording_${System.currentTimeMillis()}",
            title = title,
            notes = notes,
            difficulty = MidiShakuConverter.computeSongComplexity(notes),
            timeSignature = TimeSignature.COMMON_TIME,
          )

        _uiState.value =
          _uiState.value.copy(
            selectedSong = song,
            songNotes = notes,
            totalNotes = notes.size,
            currentNoteIndex = 0,
            playbackNoteIndex = 0,
            playbackProgress = 0f,
            isPlaybackInPause = false,
            isPlaying = false,
            isProcessing = false,
            processingProgress = 1f,
            statusMessage = "Transcription complete.",
            errorTitle = null,
            errorMessage = null,
          )
        currentNoteIndex = 0
        hasPlayedOnce = false
      } catch (e: Exception) {
        showError("Transcription Error", e.message ?: "Failed to transcribe recording.")
      }
    }
  }

  fun playSongByMachine() {
    val song = _uiState.value.selectedSong ?: return
    val notes = song.notes
    if (notes.isEmpty()) return

    if (isPaused) {
      isPaused = false
      _uiState.value = _uiState.value.copy(isPlaying = true, isPlaybackInPause = false)
    } else if (!hasPlayedOnce) {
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
        val msPer16th = 60000.0 / _uiState.value.bpm.toDouble() / 4.0
        _uiState.value = _uiState.value.copy(isPlaying = true)

        val startIndex = max(0, _uiState.value.playbackNoteIndex)
        for (i in startIndex until notes.size) {
          while (isPaused) {
            delay(50)
          }
          if (!_uiState.value.isPlaying) break

          val note = notes[i]
          val durationMs = (note.noteDuration * msPer16th).toLong().coerceAtLeast(1L)
          val steps = max(1, (durationMs / 50L).toInt())
          for (step in 1..steps) {
            while (isPaused) {
              delay(50)
            }
            if (!_uiState.value.isPlaying) break
            _uiState.value =
              _uiState.value.copy(
                playbackNoteIndex = i,
                playbackProgress = step.toFloat() / steps.toFloat(),
                currentNoteIndex = i,
              )
            delay(durationMs / steps)
          }
        }

        _uiState.value =
          _uiState.value.copy(
            isPlaying = false,
            playbackProgress = 0f,
          )
      }
  }

  fun pausePlaying() {
    isPaused = true
    _uiState.value = _uiState.value.copy(isPlaying = false, isPlaybackInPause = true)
  }

  fun stopPlaying() {
    isPaused = false
    playJob?.cancel()
    playJob = null
    currentNoteIndex = 0
    _uiState.value =
      _uiState.value.copy(
        isPlaying = false,
        playbackNoteIndex = 0,
        playbackProgress = 0f,
        currentNoteIndex = 0,
        isPlaybackInPause = false,
      )
  }

  fun onNoteClicked(index: Int) {
    currentNoteIndex = index
    _uiState.value =
      _uiState.value.copy(
        currentNoteIndex = index,
        playbackNoteIndex = index,
        playbackProgress = 0f,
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

  private fun showError(
    title: String,
    message: String,
  ) {
    _uiState.value =
      _uiState.value.copy(
        isProcessing = false,
        statusMessage = "Transcription failed.",
        errorTitle = title,
        errorMessage = message,
      )
  }

  override fun onCleared() {
    super.onCleared()
    playJob?.cancel()
    processingScope.cancel()
  }
}
