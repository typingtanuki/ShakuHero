package com.shaku.hero.audio

interface AnnotationAudioPlayer {
  fun prepare(
    audioPath: String,
    onPrepared: (durationMs: Long) -> Unit,
    onCompleted: () -> Unit,
    onFailure: (String) -> Unit,
  )

  fun play()

  fun pause()

  /** Changes rate without changing pitch, source-time position, or starting paused audio. */
  fun setPlaybackSpeed(speed: Float)

  fun seekTo(positionMs: Long)

  fun currentPositionMs(): Long

  fun stop()
}
