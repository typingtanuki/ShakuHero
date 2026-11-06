package com.shaku.hero.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Process
import com.shaku.hero.data.PerformanceTake
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.max

class TonePlayerAndroid : TonePlayer {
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

  // Track the current note instance to prevent older stop-timers from killing new notes
  private val currentNoteId = AtomicLong(0)
  private val restartTakePlayback = AtomicBoolean(false)

  @Volatile
  private var lastFrequency = -1f

  @Volatile
  private var lastStopTime = 0L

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
    return if (track.state == AudioTrack.STATE_INITIALIZED) track else null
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

  override fun prepare() {
    startAudioThread()
    val track = ensureAudioTrack()
    if (track != null && track.playState != AudioTrack.PLAYSTATE_PLAYING) {
      try {
        track.play()
      } catch (e: Exception) {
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
    startAudioThread()
    val track = ensureAudioTrack()
    if (track != null && track.playState != AudioTrack.PLAYSTATE_PLAYING) {
      try {
        track.play()
      } catch (e: Exception) {
        synchronized(audioTrackLock) {
          audioTrack = null
        }
      }
    }

    val myNoteId = currentNoteId.incrementAndGet()

    val now = MonotonicTime.nowMs()
    if (abs(frequency - lastFrequency) < 0.1f && (generator.isNoteActive || now - lastStopTime < 300L)) {
      generator.triggerAtari()
    }
    lastFrequency = frequency

    if (repeatArticulation) generator.triggerRepeatArticulation()

    generator.targetFrequency = frequency
    generator.setVolumeRamp(volume, endVolume, durationMs)
    generator.attackStrength = attackStrength
    generator.releaseStrength = releaseStrength
    generator.vibratoDepth = vibrato
    generator.tremoloAmplitude = tremoloAmplitude
    generator.pitchBendSemitones = pitchBend
    generator.decayRate = decay
    generator.expression = expression
    generator.brightness = brightness
    generator.aftertouch = aftertouch
    generator.portamentoEnabled = portamento

    generator.isNoteActive = true

    if (durationMs > 0) {
      android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
        // Only stop if this specific note instance is still the active one
        if (currentNoteId.get() == myNoteId) {
          stopTone()
        }
      }, durationMs)
    }
  }

  override fun stopTone() {
    if (generator.isNoteActive) {
      lastStopTime = MonotonicTime.nowMs()
      generator.isNoteActive = false
    }
  }

  override fun startTakePlayback(
    take: PerformanceTake,
    takeMix: Float,
  ) {
    takeSamples = take.samples
    takeSampleRate = take.sampleRate
    this.takeMix = takeMix.coerceIn(0f, 1f)
    takePlaybackSelected = true
    isTakePlaying = true
    restartTakePlayback.set(true)
    startAudioThread()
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
