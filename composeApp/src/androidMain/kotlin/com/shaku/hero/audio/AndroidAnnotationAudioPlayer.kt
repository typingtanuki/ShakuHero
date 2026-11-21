package com.shaku.hero.audio

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri

class AndroidAnnotationAudioPlayer(
  private val context: Context,
) : AnnotationAudioPlayer {
  private var activePlayer: MediaPlayer? = null
  private var playbackSpeed = 1f
  private var isPrepared = false

  override fun prepare(
    audioPath: String,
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
          isPrepared = true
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
          isPrepared = false
          failed.release()
          onFailure("Could not play annotation recording $audioPath")
        }
        true
      }
      if (audioPath.startsWith("annotation-audio://")) {
        val recordingName = audioPath.removePrefix("annotation-audio://")
        context.assets.openFd("annotation-audio/$recordingName.wav").use { descriptor ->
          player.setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.length)
        }
      } else if (audioPath.startsWith("content://")) {
        player.setDataSource(context, Uri.parse(audioPath))
      } else {
        player.setDataSource(audioPath)
      }
      player.prepareAsync()
    } catch (exception: Exception) {
      stop()
      onFailure(exception.message ?: "Could not open annotation recording $audioPath")
    }
  }

  override fun play() {
    activePlayer?.let { player ->
      if (!player.isPlaying) {
        if (player.currentPosition >= player.duration) player.seekTo(0)
        player.playbackParams = player.playbackParams.setSpeed(playbackSpeed).setPitch(playbackSpeed)
        if (!player.isPlaying) player.start()
      }
    }
  }

  override fun pause() {
    activePlayer?.let { player ->
      if (player.isPlaying) player.pause()
    }
  }

  override fun setPlaybackSpeed(speed: Float) {
    if (playbackSpeed == speed) return
    playbackSpeed = speed
    val player = activePlayer ?: return
    if (isPrepared && player.isPlaying) {
      player.playbackParams = player.playbackParams.setSpeed(speed).setPitch(speed)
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
    isPrepared = false
    player.release()
  }
}
