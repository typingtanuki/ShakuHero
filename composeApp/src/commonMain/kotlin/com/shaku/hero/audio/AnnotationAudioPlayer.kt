package com.shaku.hero.audio

interface AnnotationAudioPlayer {
  fun prepare(
    recordingName: String,
    onPrepared: (durationMs: Long) -> Unit,
    onCompleted: () -> Unit,
    onFailure: (String) -> Unit,
  )

  fun play()

  fun pause()

  fun seekTo(positionMs: Long)

  fun currentPositionMs(): Long

  fun stop()
}
