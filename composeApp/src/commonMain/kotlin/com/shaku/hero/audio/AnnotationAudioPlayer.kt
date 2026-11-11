package com.shaku.hero.audio

interface AnnotationAudioPlayer {
  fun play(
    recordingName: String,
    speed: Float,
    onStarted: () -> Unit,
    onCompleted: () -> Unit,
    onFailure: (String) -> Unit,
  )

  fun stop()
}
