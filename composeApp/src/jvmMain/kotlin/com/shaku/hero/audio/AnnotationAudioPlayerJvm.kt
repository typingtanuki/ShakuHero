package com.shaku.hero.audio

import java.awt.EventQueue
import java.io.BufferedInputStream
import java.io.File
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine
import kotlin.concurrent.thread
import kotlin.math.roundToInt

class AnnotationAudioPlayerJvm : AnnotationAudioPlayer {
  private val lock = Object()
  private var active: Playback? = null
  private var speed = 1f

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
          File(audioPath).inputStream()
        }
      val playback =
        BufferedInputStream(input).use { source ->
          AudioSystem.getAudioInputStream(source).use { stream ->
            val format = AudioFormat(stream.format.sampleRate, 16, stream.format.channels, true, false)
            val pcm =
              if (format.matches(stream.format)) {
                stream.readAllBytes()
              } else {
                AudioSystem.getAudioInputStream(format, stream).use { it.readAllBytes() }
              }
            val line = AudioSystem.getSourceDataLine(format)
            try {
              line.open(format, (format.sampleRate.toInt() / 20) * format.frameSize)
              Playback(line, pcm, speed)
            } catch (exception: Exception) {
              line.close()
              throw exception
            }
          }
        }
      synchronized(lock) {
        active = playback
        thread(name = "annotation-audio", isDaemon = true) { stream(playback, onCompleted, onFailure) }
      }
      onPrepared(playback.durationMs)
    } catch (exception: Exception) {
      stop()
      onFailure(exception.message ?: "Could not open annotation recording $audioPath")
    }
  }

  override fun play() {
    synchronized(lock) {
      val playback = active ?: return
      if (playback.playing) return
      if (playback.positionFrames() >= playback.frameCount) playback.rebase(0.0)
      playback.revision++
      playback.playing = true
      playback.line.start()
      lock.notifyAll()
    }
  }

  override fun pause() {
    synchronized(lock) {
      val playback = active ?: return
      playback.revision++
      if (!playback.playing) return
      playback.line.stop()
      playback.rebase(playback.positionFrames())
      playback.playing = false
    }
  }

  override fun setPlaybackSpeed(speed: Float) {
    synchronized(lock) {
      if (this.speed == speed) return
      this.speed = speed
      val playback = active ?: return
      playback.rebase(playback.positionFrames())
      playback.speed = speed
    }
  }

  override fun seekTo(positionMs: Long) {
    synchronized(lock) {
      val playback = active ?: return
      playback.revision++
      val frame = (positionMs.coerceIn(0L, playback.durationMs) * playback.sampleRate / 1000.0).roundToInt()
      playback.rebase(if (positionMs >= playback.durationMs) playback.frameCount.toDouble() else frame.toDouble())
    }
  }

  override fun currentPositionMs(): Long =
    synchronized(lock) {
      val playback = active ?: return 0L
      (playback.positionFrames() * 1000.0 / playback.sampleRate).toLong()
    }

  override fun stop() {
    synchronized(lock) {
      val playback = active ?: return
      active = null
      playback.line.close()
      lock.notifyAll()
    }
  }

  private fun stream(
    playback: Playback,
    onCompleted: () -> Unit,
    onFailure: (String) -> Unit,
  ) {
    try {
      synchronized(lock) {
        while (active === playback) {
          if (!playback.playing) {
            lock.wait()
            continue
          }
          if (playback.positionFrames() >= playback.frameCount) {
            playback.line.stop()
            playback.rebase(playback.frameCount.toDouble())
            playback.playing = false
            val revision = playback.revision
            EventQueue.invokeLater {
              if (synchronized(lock) { active === playback && playback.revision == revision }) onCompleted()
            }
          } else if (!playback.writeAvailable()) {
            lock.wait(4L)
          }
        }
      }
    } catch (exception: Exception) {
      EventQueue.invokeLater {
        if (synchronized(lock) { active === playback }) {
          stop()
          onFailure(exception.message ?: "Could not play annotation audio.")
        }
      }
    }
  }

  private class Playback(
    val line: SourceDataLine,
    private val pcm: ByteArray,
    var speed: Float,
  ) {
    val sampleRate = line.format.sampleRate.toDouble()
    private val frameSize = line.format.frameSize
    val frameCount = pcm.size / frameSize
    val durationMs = (frameCount * 1000.0 / sampleRate).toLong()
    private val output = ByteArray((sampleRate.toInt() / 100) * frameSize)
    var playing = false
    var revision = 0L
    private var sourceOrigin = 0.0
    private var lineOrigin = line.longFramePosition
    private var framesWritten = 0L

    fun positionFrames(): Double =
      (sourceOrigin + (line.longFramePosition - lineOrigin).coerceIn(0L, framesWritten) * speed.toDouble())
        .coerceAtMost(frameCount.toDouble())

    fun rebase(sourceFrame: Double) {
      line.flush()
      sourceOrigin = sourceFrame
      lineOrigin = line.longFramePosition
      framesWritten = 0L
    }

    fun writeAvailable(): Boolean {
      val limit = minOf(output.size, line.available()) / frameSize
      val start = sourceOrigin + framesWritten * speed.toDouble()
      val bytes = renderAnnotationPcm(pcm, output, frameSize, start, speed.toDouble(), limit)
      if (bytes == 0) return false
      framesWritten += line.write(output, 0, bytes) / frameSize
      return true
    }
  }
}

internal fun renderAnnotationPcm(
  pcm: ByteArray,
  output: ByteArray,
  frameSize: Int,
  startFrame: Double,
  speed: Double,
  frameLimit: Int,
): Int {
  val frameCount = pcm.size / frameSize
  if (speed == 1.0 && startFrame == startFrame.toInt().toDouble()) {
    val start = startFrame.toInt()
    val bytes = minOf(frameLimit, (frameCount - start).coerceAtLeast(0)) * frameSize
    if (bytes > 0) pcm.copyInto(output, startIndex = start * frameSize, endIndex = start * frameSize + bytes)
    return bytes
  }
  var writtenFrames = 0
  while (writtenFrames < frameLimit) {
    val position = startFrame + writtenFrames * speed
    val frame = position.toInt()
    if (frame >= frameCount) break
    val next = minOf(frame + 1, frameCount - 1)
    val fraction = position - frame
    for (channel in 0 until frameSize step 2) {
      val first = pcm.readPcm16(frame * frameSize + channel)
      val second = pcm.readPcm16(next * frameSize + channel)
      val sample = (first + (second - first) * fraction).roundToInt()
      val offset = writtenFrames * frameSize + channel
      output[offset] = sample.toByte()
      output[offset + 1] = (sample shr 8).toByte()
    }
    writtenFrames++
  }
  return writtenFrames * frameSize
}

private fun ByteArray.readPcm16(index: Int): Int = (this[index].toInt() and 0xff) or (this[index + 1].toInt() shl 8)
