package com.shaku.hero.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Process
import com.shaku.hero.data.PerformanceTake
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

internal class TonePlayerAndroid : SampleClockTonePlayer {
  override val sampleRateHz: Int
    get() = outputSampleRate

  override fun currentSamplePosition(): Long = generator.currentSamplePosition

  override fun beginScheduledPlayback(): Long = generator.beginScheduledPlayback()

  override fun schedule(event: TonePlaybackEvent): Boolean = generator.schedule(event)

  private val outputSampleRate: Int =
    AudioTrack
      .getNativeOutputSampleRate(AudioManager.STREAM_MUSIC)
      .takeIf { it > 0 } ?: 44100
  private val chunkSize = 64
  private val recreateBackoffMs = 20L
  private val generator = ToneGenerator(outputSampleRate.toFloat())

  @Volatile
  private var isRunning = false

  @Volatile
  private var audioThread: Thread? = null

  private var audioTrack: AudioTrack? = null
  private val audioTrackLock = Any()
  private val audioThreadLock = Any()

  private val restartTakePlayback = AtomicBoolean(false)

  @Volatile
  private var takeSamples: ShortArray? = null

  @Volatile
  private var takeSampleRate = outputSampleRate

  @Volatile
  private var takeMix = 0f

  @Volatile
  private var takePlaybackSelected = false

  @Volatile
  private var isTakePlaying = false

  private var takePlaybackPosition = 0.0

  private fun buildAudioTrack(): AudioTrack? {
    val minBufSize =
      AudioTrack.getMinBufferSize(
        outputSampleRate,
        AudioFormat.CHANNEL_OUT_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
      )
    if (minBufSize <= 0) {
      return null
    }

    val attributesBuilder =
      AudioAttributes
        .Builder()
        .setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)

    @Suppress("DEPRECATION")
    attributesBuilder.setFlags(AudioAttributes.FLAG_LOW_LATENCY)

    val format =
      AudioFormat
        .Builder()
        .setSampleRate(outputSampleRate)
        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
        .build()

    val bufferSizeInBytes = max(minBufSize, chunkSize * 2)
    val trackBuilder =
      AudioTrack
        .Builder()
        .setAudioAttributes(attributesBuilder.build())
        .setAudioFormat(format)
        .setBufferSizeInBytes(bufferSizeInBytes)
        .setTransferMode(AudioTrack.MODE_STREAM)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      trackBuilder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
    }

    val track = trackBuilder.build()
    if (track.state == AudioTrack.STATE_INITIALIZED) return track
    track.release()
    return null
  }

  private fun ensureAudioTrack(): AudioTrack? {
    synchronized(audioTrackLock) {
      val current = audioTrack
      if (current != null && current.state == AudioTrack.STATE_INITIALIZED) {
        return current
      }

      try {
        current?.release()
      } catch (e: Exception) {
      }

      val rebuilt = buildAudioTrack()
      audioTrack = rebuilt
      return rebuilt
    }
  }

  private fun startAudioThread() {
    synchronized(audioThreadLock) {
      if (audioThread?.isAlive == true) return
      isRunning = true
      audioThread =
        Thread {
          Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
          val buffer = ShortArray(chunkSize)

          try {
            while (isRunning) {
              val track = ensureAudioTrack()
              if (track == null) {
                try {
                  Thread.sleep(recreateBackoffMs)
                } catch (_: InterruptedException) {
                }
                continue
              }

              if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                try {
                  track.play()
                } catch (_: Exception) {
                  synchronized(audioTrackLock) {
                    audioTrack = null
                  }
                  continue
                }
              }

              for (i in 0 until chunkSize) {
                if (restartTakePlayback.getAndSet(false)) takePlaybackPosition = 0.0
                val take = takeSamples
                var takeSample = 0f
                if (isTakePlaying && take != null) {
                  val index = takePlaybackPosition.toInt()
                  if (index >= take.size) {
                    isTakePlaying = false
                  } else {
                    takeSample = take[index].toFloat() / Short.MAX_VALUE
                    takePlaybackPosition += takeSampleRate.toDouble() / outputSampleRate
                  }
                }
                val guideSample = generator.nextSample().toFloat()
                val mix = if (takePlaybackSelected) takeMix else 0f
                buffer[i] = (mixTakeAndGuide(guideSample, takeSample, mix) * Short.MAX_VALUE).toInt().toShort()
              }

              val written = track.write(buffer, 0, chunkSize, AudioTrack.WRITE_BLOCKING)
              if (written < 0) {
                synchronized(audioTrackLock) {
                  audioTrack = null
                }
              }
            }
          } finally {
            synchronized(audioTrackLock) {
              audioTrack?.let { track ->
                try {
                  track.stop()
                } catch (_: Exception) {
                }
                try {
                  track.release()
                } catch (_: Exception) {
                }
              }
              audioTrack = null
            }
            audioThread = null
          }
        }.apply {
          name = "TonePlayerAndroidThread"
          priority = Thread.MAX_PRIORITY
          start()
        }
    }
  }

  override suspend fun prepare(): Result<Unit> =
    withContext(Dispatchers.IO) {
      try {
        val track =
          ensureAudioTrack()
            ?: return@withContext Result.failure(
              IllegalStateException(
                "No compatible Android audio output device is available. Connect or select a speaker or headphones, then retry playback.",
              ),
            )
        if (track.playState != AudioTrack.PLAYSTATE_PLAYING) track.play()
        startAudioThread()
        Result.success(Unit)
      } catch (exception: Exception) {
        synchronized(audioTrackLock) {
          try {
            audioTrack?.release()
          } catch (_: Exception) {
          }
          audioTrack = null
        }
        Result.failure(
          IllegalStateException(
            "No compatible Android audio output device is available. Connect or select a speaker or headphones, then retry playback.",
            exception,
          ),
        )
      }
    }

  private fun ensurePreparedOutput() {
    check(audioTrack?.state == AudioTrack.STATE_INITIALIZED && audioThread?.isAlive == true) {
      "Android audio output is not prepared. Retry playback after the output is available."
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
    ensurePreparedOutput()

    val generation = beginScheduledPlayback()
    check(
      scheduleTone(
        generation = generation,
        samplePosition = currentSamplePosition(),
        durationMs = durationMs,
        frequency = frequency,
        volume = volume,
        endVolume = endVolume,
        attackStrength = attackStrength,
        releaseStrength = releaseStrength,
        vibrato = vibrato,
        tremoloAmplitude = tremoloAmplitude,
        pitchBend = pitchBend,
        decay = decay,
        expression = expression,
        brightness = brightness,
        aftertouch = aftertouch,
        portamento = portamento,
        repeatArticulation = repeatArticulation,
      ),
    ) { "Tone playback event queue is full." }
  }

  override fun stopTone() {
    beginScheduledPlayback()
  }

  override fun startTakePlayback(
    take: PerformanceTake,
    takeMix: Float,
  ) {
    ensurePreparedOutput()
    takeSamples = take.samples
    takeSampleRate = take.sampleRate
    this.takeMix = takeMix.coerceIn(0f, 1f)
    takePlaybackSelected = true
    isTakePlaying = true
    restartTakePlayback.set(true)
  }

  override fun setTakeMix(takeMix: Float) {
    this.takeMix = takeMix.coerceIn(0f, 1f)
  }

  override fun pauseTakePlayback() {
    isTakePlaying = false
  }

  override fun resumeTakePlayback() {
    if (takeSamples != null) isTakePlaying = true
  }

  override fun stopTakePlayback() {
    isTakePlaying = false
    takePlaybackSelected = false
    takeSamples = null
    restartTakePlayback.set(true)
  }

  override fun release() {
    stopTone()
    isRunning = false
    audioThread?.interrupt()
  }

  override fun getLatencyMs(): Long {
    val track = audioTrack ?: return 0
    return try {
      // AudioTrack.getLatency() is a hidden method that returns the latency in ms.
      val method = track.javaClass.getMethod("getLatency")
      (method.invoke(track) as Int).toLong()
    } catch (e: Exception) {
      // Fallback: estimate from buffer size
      (track.bufferSizeInFrames * 1000L) / outputSampleRate
    }
  }
}
