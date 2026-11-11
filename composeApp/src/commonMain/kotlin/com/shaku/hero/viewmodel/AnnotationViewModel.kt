package com.shaku.hero.viewmodel

import androidx.lifecycle.ViewModel
import com.shaku.hero.audio.AnnotationAudioPlayer
import com.shaku.hero.audio.MonotonicTime
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.ShakuhachiSongDatabase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal const val ANNOTATION_PLAYBACK_SPEED = 0.5f

internal enum class AudioAnnotationAction {
  NOTE_START,
  BETWEEN_NOTES,
  NOTE_END,
  ATARI,
  VIBRATO,
}

private val gotRecordingNamesBySongId =
  mapOf(
    "lament-of-the-storm" to "GOT-Lament-of-the-Storm",
    "shadows-in-the-fog" to "GOT-Shadows-In-The-Fog",
    "sun-warm-embrace" to "GOT-The-Suns-Warm-Embrace",
  )

data class AnnotationUiState(
  val songs: List<ShakuhachiSong>,
  val selectedSong: ShakuhachiSong?,
  val isPlaying: Boolean = false,
  val isPreparing: Boolean = false,
  val annotationCount: Int = 0,
  val status: String = "Select a GOT recording, then start half-speed playback.",
)

class AnnotationViewModel(
  songDatabase: ShakuhachiSongDatabase,
  private val audioPlayer: AnnotationAudioPlayer?,
  private val log: (String) -> Unit = ::println,
) : ViewModel() {
  private val gotSongs =
    songDatabase
      .getAllSongs()
      .filter { song -> song.id in gotRecordingNamesBySongId }
  private val _uiState = MutableStateFlow(AnnotationUiState(gotSongs, gotSongs.firstOrNull()))
  val uiState: StateFlow<AnnotationUiState> = _uiState.asStateFlow()

  private var playbackStartedAtMs: Long? = null
  private var activeSessionId: Long? = null

  fun selectSong(song: ShakuhachiSong) {
    if (song !in gotSongs) return
    stopPlayback()
    _uiState.value = _uiState.value.copy(selectedSong = song, status = "Selected ${song.title}.")
  }

  fun startPlayback() {
    val song = _uiState.value.selectedSong ?: return
    val player =
      audioPlayer ?: run {
        _uiState.value = _uiState.value.copy(status = "Audio playback is unavailable on this device.")
        return
      }
    val recordingName = gotRecordingNamesBySongId[song.id] ?: return
    stopPlayback()
    val sessionId = MonotonicTime.nowMs()
    activeSessionId = sessionId
    playbackStartedAtMs = null
    _uiState.value = _uiState.value.copy(isPlaying = false, isPreparing = true, annotationCount = 0, status = "Preparing ${song.title}…")
    player.play(
      recordingName = recordingName,
      speed = ANNOTATION_PLAYBACK_SPEED,
      onStarted = {
        playbackStartedAtMs = MonotonicTime.nowMs()
        _uiState.value = _uiState.value.copy(isPlaying = true, isPreparing = false, status = "Playing ${song.title} at half speed.")
        log("GOT_AUDIO_ANNOTATION session=$sessionId songId=${song.id} event=playback_start speed=$ANNOTATION_PLAYBACK_SPEED")
      },
      onCompleted = { finishPlayback("Playback finished.") },
      onFailure = { message -> finishPlayback(message) },
    )
  }

  fun stopPlayback() {
    audioPlayer?.stop()
    if (_uiState.value.isPlaying || _uiState.value.isPreparing) finishPlayback("Playback stopped.")
  }

  internal fun record(action: AudioAnnotationAction) {
    val state = _uiState.value
    val startedAt = playbackStartedAtMs
    val sessionId = activeSessionId
    val song = state.selectedSong
    if (!state.isPlaying || startedAt == null || sessionId == null || song == null) return
    val elapsedMs = (MonotonicTime.nowMs() - startedAt).coerceAtLeast(0L)
    log("GOT_AUDIO_ANNOTATION session=$sessionId songId=${song.id} event=${action.name.lowercase()} elapsedMs=$elapsedMs")
    _uiState.value = state.copy(annotationCount = state.annotationCount + 1)
  }

  override fun onCleared() {
    stopPlayback()
    super.onCleared()
  }

  private fun finishPlayback(status: String) {
    playbackStartedAtMs = null
    _uiState.value = _uiState.value.copy(isPlaying = false, isPreparing = false, status = status)
  }
}
