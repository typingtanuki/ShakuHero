package com.shaku.hero.audio

import com.shaku.hero.data.AudioResourceLimits
import java.awt.EventQueue
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.util.concurrent.CancellationException
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine
import kotlin.concurrent.thread
import kotlin.math.ceil
import kotlin.math.roundToInt

class AnnotationAudioPlayerJvm : AnnotationAudioPlayer {
  private val lock = Object()
  private var active: Playback? = null
  private var currentPreparation: Preparation? = null
  private var speed = 1f

  override fun prepare(
    audioPath: String,
    onPrepared: (durationMs: Long) -> Unit,
    onCompleted: () -> Unit,
    onFailure: (String) -> Unit,
  ) {
    val preparation =
      synchronized(lock) {
        currentPreparation?.cancel()
        active?.line?.close()
        active = null
        lock.notifyAll()
        Preparation().also { currentPreparation = it }
      }
    val worker =
      thread(name = "annotation-audio-prepare", isDaemon = true) {
        var createdLine: SourceDataLine? = null
        try {
          preparation.checkCancelled()
          val rawInput =
            if (audioPath.startsWith("annotation-audio://")) {
              val recordingName = audioPath.removePrefix("annotation-audio://")
              javaClass.getResourceAsStream("/annotation-audio/$recordingName.wav")
                ?: error("Annotation recording $recordingName is not packaged")
            } else {
              File(audioPath).inputStream()
            }
          val source = BufferedInputStream(rawInput)
          preparation.installInput(source)
          preparation.checkCancelled()
          val playback =
            source.use {
              AudioSystem.getAudioInputStream(source).use { stream ->
                preparation.checkCancelled()
                val format = AudioFormat(stream.format.sampleRate, 16, stream.format.channels, true, false)
                val pcm =
                  if (format.matches(stream.format)) {
                    readAnnotationPcm(stream) { preparation.cancelled }
                  } else {
                    AudioSystem.getAudioInputStream(format, stream).use { converted ->
                      readAnnotationPcm(converted) { preparation.cancelled }
                    }
                  }
                preparation.checkCancelled()
                val line = AudioSystem.getSourceDataLine(format)
                createdLine = line
                line.open(format, (format.sampleRate.toInt() / 20) * format.frameSize)
                preparation.checkCancelled()
                Playback(line, pcm, synchronized(lock) { speed })
              }
            }
          val installed =
            synchronized(lock) {
              if (currentPreparation !== preparation || preparation.cancelled) {
                false
              } else {
                active = playback
                thread(name = "annotation-audio", isDaemon = true) { stream(playback, onCompleted, onFailure) }
                true
              }
            }
          if (installed) {
            createdLine = null
            EventQueue.invokeLater {
              if (synchronized(lock) { currentPreparation === preparation && active === playback }) {
                onPrepared(playback.durationMs)
              }
            }
          } else {
            playback.line.close()
          }
        } catch (exception: Exception) {
          createdLine?.close()
          if (!preparation.cancelled) {
            EventQueue.invokeLater {
              val shouldNotify =
                synchronized(lock) {
                  if (currentPreparation === preparation) {
                    currentPreparation = null
                    true
                  } else {
                    false
                  }
                }
              if (shouldNotify) onFailure(exception.message ?: "Could not open annotation recording $audioPath")
            }
          }
        } finally {
          preparation.closeInput()
        }
      }
    preparation.installWorker(worker)
  }

  private class Preparation {
    @Volatile
    var cancelled = false
      private set
    private var input: InputStream? = null
    private var worker: Thread? = null

    @Synchronized
    fun installWorker(worker: Thread) {
      this.worker = worker
      if (cancelled) worker.interrupt()
    }

    @Synchronized
    fun installInput(source: InputStream) {
      if (cancelled) {
        runCatching { source.close() }
      } else {
        input = source
      }
    }

    @Synchronized
    fun cancel() {
      cancelled = true
      worker?.interrupt()
      runCatching { input?.close() }
      input = null
    }

    @Synchronized
    fun closeInput() {
      runCatching { input?.close() }
      input = null
    }

    fun checkCancelled() {
      if (cancelled) throw CancellationException()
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
      val position = playback.positionFrames()
      playback.speed = speed
      playback.rebase(position)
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
      currentPreparation?.cancel()
      currentPreparation = null
      active?.line?.close()
      active = null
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
    private val timeStretcher = PcmTimeStretcher(pcm, frameSize, sampleRate.toFloat())
    var playing = false
    var revision = 0L
    private var sourceOrigin = 0.0
    private var lineOrigin = line.longFramePosition
    private var framesWritten = 0L
    private var outputFrameLimit = ceil(frameCount / speed.toDouble()).toLong()
    private var pendingOutputOffset = 0
    private var pendingOutputBytes = 0

    init {
      timeStretcher.reset(0.0, speed.toDouble())
    }

    fun positionFrames(): Double =
      (sourceOrigin + (line.longFramePosition - lineOrigin).coerceIn(0L, framesWritten) * speed.toDouble())
        .coerceAtMost(frameCount.toDouble())

    fun rebase(sourceFrame: Double) {
      line.flush()
      sourceOrigin = sourceFrame.coerceIn(0.0, frameCount.toDouble())
      lineOrigin = line.longFramePosition
      framesWritten = 0L
      outputFrameLimit = ceil((frameCount - sourceOrigin).coerceAtLeast(0.0) / speed.toDouble()).toLong()
      pendingOutputOffset = 0
      pendingOutputBytes = 0
      timeStretcher.reset(sourceOrigin, speed.toDouble())
    }

    fun writeAvailable(): Boolean {
      val availableBytes = minOf(output.size, line.available())
      val availableFrameBytes = availableBytes / frameSize * frameSize
      if (pendingOutputBytes == 0) {
        val remainingFrames = (outputFrameLimit - framesWritten).coerceAtLeast(0L)
        val frameLimit =
          minOf(
            availableFrameBytes / frameSize,
            remainingFrames.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
          )
        if (frameLimit == 0) return false
        val start = sourceOrigin + framesWritten * speed.toDouble()
        pendingOutputBytes =
          if (speed == 1f) {
            renderAnnotationPcm(pcm, output, frameSize, start, frameLimit)
          } else {
            timeStretcher.render(output, frameLimit)
          }
        pendingOutputOffset = 0
      }
      val bytesToWrite = minOf(pendingOutputBytes, availableFrameBytes)
      if (bytesToWrite < frameSize) return false
      val bytesWritten = line.write(output, pendingOutputOffset, bytesToWrite)
      pendingOutputOffset += bytesWritten
      pendingOutputBytes -= bytesWritten
      framesWritten += bytesWritten / frameSize
      if (pendingOutputBytes == 0) pendingOutputOffset = 0
      return bytesWritten > 0
    }
  }
}

internal fun readAnnotationPcm(
  stream: AudioInputStream,
  isCancelled: () -> Boolean = { false },
): ByteArray {
  val maxBytes = AudioResourceLimits.MAX_DECODED_AUDIO_BUFFER_BYTES.toInt()
  val frameSize = stream.format.frameSize
  require(frameSize in 1..8_192) { "Unsupported annotation audio frame size." }
  val limit = maxBytes / frameSize * frameSize
  val frameLength = stream.frameLength
  val expectedBytes =
    if (frameLength == AudioSystem.NOT_SPECIFIED.toLong()) {
      null
    } else {
      require(frameLength >= 0L) { "Invalid annotation audio frame length." }
      val bytes = Math.multiplyExact(frameLength, frameSize.toLong())
      require(bytes <= limit) { AudioResourceLimits.MAX_DECODED_AUDIO_ERROR }
      bytes.toInt()
    }
  if (expectedBytes == 0) return ByteArray(0)

  val initialCapacity =
    expectedBytes
      ?: minOf(8_192 - 8_192 % frameSize, limit)
  var pcm = ByteArray(initialCapacity)
  var size = 0
  val overflowFrame = if (expectedBytes == null) ByteArray(frameSize) else null
  while (true) {
    if (isCancelled()) throw CancellationException()
    if (expectedBytes != null && size == expectedBytes) return pcm
    if (size == limit) {
      val extraRead = stream.read(overflowFrame!!, 0, frameSize)
      if (extraRead < 0) return pcm
      if (extraRead == 0) continue
      throw IllegalArgumentException(AudioResourceLimits.MAX_DECODED_AUDIO_ERROR)
    }
    if (size == pcm.size) {
      val requestedCapacity = maxOf(8_192, pcm.size * 2)
      val grownCapacity = minOf(requestedCapacity - requestedCapacity % frameSize, limit)
      check(grownCapacity > pcm.size) { AudioResourceLimits.MAX_DECODED_AUDIO_ERROR }
      pcm = pcm.copyOf(grownCapacity)
    }
    val bytesAvailable = minOf(pcm.size - size, limit - size)
    val readLength = bytesAvailable - bytesAvailable % frameSize
    if (readLength == 0) continue
    val read = stream.read(pcm, size, readLength)
    when {
      read < 0 -> return if (size == pcm.size) pcm else pcm.copyOf(size)
      read == 0 -> continue
      else -> {
        check(read % frameSize == 0) { "Annotation audio stream ended mid-frame." }
        size += read
      }
    }
  }
}

internal fun renderAnnotationPcm(
  pcm: ByteArray,
  output: ByteArray,
  frameSize: Int,
  startFrame: Double,
  frameLimit: Int,
): Int {
  val frameCount = pcm.size / frameSize
  if (startFrame == startFrame.toInt().toDouble()) {
    val start = startFrame.toInt()
    val bytes = minOf(frameLimit, (frameCount - start).coerceAtLeast(0)) * frameSize
    if (bytes > 0) pcm.copyInto(output, startIndex = start * frameSize, endIndex = start * frameSize + bytes)
    return bytes
  }
  var writtenFrames = 0
  while (writtenFrames < frameLimit) {
    val position = startFrame + writtenFrames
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
