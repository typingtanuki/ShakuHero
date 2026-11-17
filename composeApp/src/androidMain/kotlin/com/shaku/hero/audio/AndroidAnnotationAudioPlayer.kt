package com.shaku.hero.audio

import android.content.Context
import android.media.MediaPlayer

class AndroidAnnotationAudioPlayer(
  private val context: Context,
) : AnnotationAudioPlayer {
  private var activePlayer: MediaPlayer? = null

  override fun prepare(
    recordingName: String,
    onPrepared: (durationMs: Long) -> Unit,
    onCompleted: () -> Unit,
    onFailure: (String) -> Unit,
  ) {
    stop()
    try {
      val player = MediaPlayer()
      activePlayer = player
      player.setOnPreparedListener { prepared ->
        if (activePlayer === prepared) {
          onPrepared(prepared.duration.toLong())
        }
      }
      player.setOnCompletionListener { completed ->
        if (activePlayer === completed) {
          onCompleted()
        }
      }
      player.setOnErrorListener { failed, _, _ ->
        if (activePlayer === failed) {
          activePlayer = null
          failed.release()
          onFailure("Could not play annotation recording $recordingName")
        }
        true
      }
      context.assets.openFd("annotation-audio/$recordingName.wav").use { descriptor ->
        player.setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.length)
      }
      player.prepareAsync()
    } catch (exception: Exception) {
      stop()
      onFailure(exception.message ?: "Could not open annotation recording $recordingName")
    }
  }

  override fun play() {
    activePlayer?.let { player ->
      if (!player.isPlaying) {
        if (player.currentPosition >= player.duration) player.seekTo(0)
        player.start()
      }
    }
  }

  override fun pause() {
    activePlayer?.let { player ->
      if (player.isPlaying) player.pause()
    }
  }

  override fun seekTo(positionMs: Long) {
    activePlayer?.let { player ->
      player.seekTo(positionMs.coerceIn(0L, player.duration.toLong()).toInt())
    }
  }

  override fun currentPositionMs(): Long = activePlayer?.currentPosition?.toLong() ?: 0L

  override fun stop() {
    val player = activePlayer ?: return
    activePlayer = null
    player.release()
  }
}
