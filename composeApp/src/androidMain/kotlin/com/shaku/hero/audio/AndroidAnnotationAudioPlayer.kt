package com.shaku.hero.audio

import android.content.Context
import android.media.MediaPlayer
import android.media.PlaybackParams

class AndroidAnnotationAudioPlayer(
  private val context: Context,
) : AnnotationAudioPlayer {
  private var activePlayer: MediaPlayer? = null

  override fun play(
    recordingName: String,
    speed: Float,
    onStarted: () -> Unit,
    onCompleted: () -> Unit,
    onFailure: (String) -> Unit,
  ) {
    stop()
    try {
      val player = MediaPlayer()
      activePlayer = player
      player.setOnPreparedListener { prepared ->
        if (activePlayer === prepared) {
          prepared.setPlaybackParams(PlaybackParams().setSpeed(speed).setPitch(speed))
          prepared.start()
          onStarted()
        }
      }
      player.setOnCompletionListener { completed ->
        if (activePlayer === completed) {
          activePlayer = null
          completed.release()
          onCompleted()
        }
      }
      player.setOnErrorListener { failed, _, _ ->
        if (activePlayer === failed) {
          activePlayer = null
          failed.release()
          onFailure("Could not play GOT recording $recordingName")
        }
        true
      }
      context.assets.openFd("annotation-audio/$recordingName.wav").use { descriptor ->
        player.setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.length)
      }
      player.prepareAsync()
    } catch (exception: Exception) {
      stop()
      onFailure(exception.message ?: "Could not open GOT recording $recordingName")
    }
  }

  override fun stop() {
    val player = activePlayer ?: return
    activePlayer = null
    player.release()
  }
}
