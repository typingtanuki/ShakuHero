package com.shaku.hero.audio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import kotlin.math.pow

class ShakuhachiSoundModelTonePlayerJvm : TonePlayer {
  private val lifecycleLock = Any()
  private val soundModel = ShakuhachiSoundModel(SAMPLE_RATE.toFloat())

  @Volatile
  private var isRunning = false

  @Volatile
  private var targetFrequency = 440f

  @Volatile
  private var startPressure = 0f

  @Volatile
  private var endPressure = 0f

  @Volatile
  private var fingeringOpenness = 0.5f

  @Volatile
  private var noteStartNanos = 0L

  @Volatile
  private var repeatArticulationStartNanos = Long.MIN_VALUE

  @Volatile
  private var noteEndNanos = 0L

  @Volatile
  private var activeLine: SourceDataLine? = null

  @Volatile
  private var audioThread: Thread? = null

  override suspend fun prepare(): Result<Unit> =
    withContext(Dispatchers.IO) {
      synchronized(lifecycleLock) {
        if (audioThread?.isAlive == true) return@synchronized Result.success(Unit)
        try {
          val format = AudioFormat(SAMPLE_RATE.toFloat(), 16, 2, true, false)
          val line = openOutputLine(format, SAMPLES_PER_CHUNK * 4 * 8)
          activeLine = line
          isRunning = true
          audioThread =
            Thread({ streamAudio(line) }, "ShakuhachiSoundModelTonePlayer").apply {
              isDaemon = true
              start()
            }
          Result.success(Unit)
        } catch (exception: Exception) {
          try {
            activeLine?.close()
          } catch (_: Exception) {
          }
          activeLine = null
          isRunning = false
          Result.failure(
            IllegalStateException(
              "No compatible audio output device is available. Connect or select a speaker or headphones, then retry playback.",
              exception,
            ),
          )
        }
      }
    }

  override fun playTone(
    frequency: Float,
    durationMs: Long,
    volume: Float,
    attackStrength: Float,
    releaseStrength: Float,
    vibrato: Float,
    tremoloAmplitude: Float,
    pitchBend: Float,
    decay: Float,
    expression: Float,
    brightness: Float,
    aftertouch: Float,
    portamento: Boolean,
    repeatArticulation: Boolean,
    endVolume: Float,
  ) {
    check(activeLine?.isOpen == true && audioThread?.isAlive == true) {
      "Sound-model audio output is not prepared. Retry playback after the output is available."
    }
    val now = System.nanoTime()
    targetFrequency = frequency * 2.0.pow(pitchBend / 12.0).toFloat()
    startPressure = (volume * expression).coerceIn(0f, 1f)
    endPressure = (endVolume * expression).coerceIn(0f, 1f)
    fingeringOpenness = brightness.coerceIn(0f, 1f)
    noteStartNanos = now
    noteEndNanos = now + durationMs.coerceAtLeast(0L) * NANOS_PER_MILLISECOND
    repeatArticulationStartNanos = if (repeatArticulation) now else Long.MIN_VALUE
  }

  override fun stopTone() {
    noteEndNanos = System.nanoTime()
  }

  override fun release() {
    val worker =
      synchronized(lifecycleLock) {
        isRunning = false
        activeLine?.close()
        activeLine = null
        audioThread.also { audioThread = null }
      }
    worker?.takeIf { it !== Thread.currentThread() }?.join()
  }

  override fun getLatencyMs(): Long {
    val line = activeLine ?: return 0L
    val format = line.format
    return (line.bufferSize.toLong() * 1000L) / (format.frameSize * format.frameRate).toLong()
  }

  private fun openOutputLine(
    format: AudioFormat,
    bufferSize: Int,
  ): SourceDataLine {
    val lineInfo = DataLine.Info(SourceDataLine::class.java, format)
    var lastFailure: Exception? = null
    for (mixerInfo in AudioSystem.getMixerInfo()) {
      var line: SourceDataLine? = null
      try {
        val mixer = AudioSystem.getMixer(mixerInfo)
        if (!mixer.isLineSupported(lineInfo)) continue
        line = mixer.getLine(lineInfo) as SourceDataLine
        line.open(format, bufferSize)
        line.start()
        return line
      } catch (exception: Exception) {
        lastFailure = exception
        line?.close()
      }
    }

    try {
      return AudioSystem.getSourceDataLine(format).apply {
        open(format, bufferSize)
        start()
      }
    } catch (exception: Exception) {
      lastFailure?.let(exception::addSuppressed)
      throw exception
    }
  }

  private fun streamAudio(line: SourceDataLine) {
    val buffer = ByteArray(SAMPLES_PER_CHUNK * 4)
    try {
      while (isRunning) {
        val chunkStartNanos = System.nanoTime()
        for (index in 0 until SAMPLES_PER_CHUNK) {
          val sampleTime = chunkStartNanos + index * NANOS_PER_SECOND / SAMPLE_RATE
          val repeatStart = repeatArticulationStartNanos
          if (repeatStart != Long.MIN_VALUE && sampleTime >= repeatStart) {
            soundModel.triggerRepeatArticulation()
            repeatArticulationStartNanos = Long.MIN_VALUE
          }
          val sample = soundModel.nextSample(targetFrequency, pressureAt(sampleTime), fingeringOpenness)
          val value = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
          val low = (value and 0xff).toByte()
          val high = (value shr 8).toByte()
          val offset = index * 4
          buffer[offset] = low
          buffer[offset + 1] = high
          buffer[offset + 2] = low
          buffer[offset + 3] = high
        }
        line.write(buffer, 0, buffer.size)
      }
    } catch (exception: Exception) {
      if (isRunning) System.err.println("Shakuhachi sound-model playback failed: ${exception.message}")
    } finally {
      synchronized(lifecycleLock) {
        if (activeLine === line) activeLine = null
        if (audioThread === Thread.currentThread()) audioThread = null
        isRunning = false
      }
      line.close()
    }
  }

  private fun pressureAt(timeNanos: Long): Float {
    val start = noteStartNanos
    val end = noteEndNanos
    if (timeNanos < start || timeNanos >= end || end <= start) return 0f
    val progress = (timeNanos - start).toFloat() / (end - start)
    return startPressure + (endPressure - startPressure) * progress
  }

  private companion object {
    const val SAMPLE_RATE = 44_100
    const val SAMPLES_PER_CHUNK = 256
    const val NANOS_PER_MILLISECOND = 1_000_000L
    const val NANOS_PER_SECOND = 1_000_000_000L
  }
}
