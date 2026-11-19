package com.shaku.hero.audio

import java.io.BufferedInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import javax.sound.sampled.LineEvent

class AnnotationAudioPlayerJvm : AnnotationAudioPlayer {
  @Volatile
  private var activeClip: Clip? = null

  @Volatile
  private var playbackActive = false

  @Synchronized
  override fun prepare(
    audioPath: String,
    onPrepared: (durationMs: Long) -> Unit,
    onCompleted: () -> Unit,
    onFailure: (String) -> Unit,
  ) {
    stop()
    try {
      val input =
        if (audioPath.startsWith("annotation-audio://")) {
          val recordingName = audioPath.removePrefix("annotation-audio://")
          javaClass.getResourceAsStream("/annotation-audio/$recordingName.wav")
            ?: error("Annotation recording $recordingName is not packaged")
        } else {
          java.io.File(audioPath).inputStream()
        }
      val clip =
        BufferedInputStream(input).use { source ->
          AudioSystem.getAudioInputStream(source).use { stream ->
            val openedClip = AudioSystem.getClip()
            openedClip.open(stream)
            openedClip
          }
        }
      activeClip = clip
      clip.addLineListener { event ->
        if (event.type == LineEvent.Type.STOP && playbackActive && clip.framePosition >= clip.frameLength) {
          playbackActive = false
          onCompleted()
        }
      }
      onPrepared(clip.microsecondLength / 1000L)
    } catch (exception: Exception) {
      stop()
      onFailure(exception.message ?: "Could not open annotation recording $audioPath")
    }
  }

  override fun play() {
    activeClip?.let { clip ->
      if (clip.framePosition >= clip.frameLength) clip.framePosition = 0
      if (!clip.isRunning) {
        playbackActive = true
        clip.start()
      }
    }
  }

  override fun pause() {
    playbackActive = false
    activeClip?.stop()
  }

  override fun seekTo(positionMs: Long) {
    activeClip?.let { clip ->
      val targetUs = positionMs.coerceAtLeast(0L) * 1000L
      clip.microsecondPosition = targetUs.coerceAtMost(clip.microsecondLength)
    }
  }

  override fun currentPositionMs(): Long = activeClip?.microsecondPosition?.div(1000L) ?: 0L

  @Synchronized
  override fun stop() {
    playbackActive = false
    activeClip?.let { clip ->
      activeClip = null
      clip.stop()
      clip.close()
    }
  }
}
