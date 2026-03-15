package com.shaku.hero.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

class TonePlayerAndroid : TonePlayer {
  companion object {
    private const val SAMPLE_RATE = 44100
    private val generator = ToneGenerator(SAMPLE_RATE.toFloat())

    @Volatile
    private var lastFrequency: Float = -1f

    @Volatile
    private var lastStopTime: Long = 0

    @Volatile
    private var isRunning = true

    private var audioTrack: AudioTrack? = null

    // Track the current note instance to prevent older stop-timers from killing new notes
    private val currentNoteId = AtomicLong(0)

    private val audioThread =
      Thread {
        val minBufSize =
          AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
          )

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
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .build()

        val trackBuilder =
          AudioTrack
            .Builder()
            .setAudioAttributes(attributesBuilder.build())
            .setAudioFormat(format)
            .setBufferSizeInBytes(minBufSize)
            .setTransferMode(AudioTrack.MODE_STREAM)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          trackBuilder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }

        audioTrack = trackBuilder.build()

        val track = audioTrack ?: return@Thread
        track.play()

        val chunkSize = 64
        val buffer = ShortArray(chunkSize)

        while (isRunning) {
          for (i in 0 until chunkSize) {
            buffer[i] = (generator.nextSample() * Short.MAX_VALUE).toInt().toShort()
          }
          track.write(buffer, 0, chunkSize, AudioTrack.WRITE_BLOCKING)
        }

        try {
          track.stop()
          track.release()
        } catch (e: Exception) {
        }
      }.apply {
        name = "TonePlayerAndroidThread"
        priority = Thread.MAX_PRIORITY
        start()
      }
  }

  override fun playTone(
    frequency: Float,
    durationMs: Long,
    volume: Float,
    atariFrequency: Float?,
    attackStrength: Float,
    releaseStrength: Float,
    vibrato: Float,
    tremolo: Float,
    pitchBend: Float,
    decay: Float,
    expression: Float,
    brightness: Float,
    aftertouch: Float,
    portamento: Boolean,
  ) {
    val now = System.currentTimeMillis()
    val isSameNote = abs(frequency - lastFrequency) < 0.1f
    val isRecent = (now - lastStopTime) < 300

    val myNoteId = currentNoteId.incrementAndGet()

    if (isSameNote && (generator.isNoteActive || isRecent)) {
      generator.triggerAtari(atariFrequency)
    }

    generator.targetFrequency = frequency
    generator.targetVolume = volume
    generator.attackStrength = attackStrength
    generator.releaseStrength = releaseStrength
    generator.vibratoDepth = vibrato
    generator.tremoloDepth = tremolo
    generator.pitchBendSemitones = pitchBend
    generator.decayRate = decay
    generator.expression = expression
    generator.brightness = brightness
    generator.aftertouch = aftertouch
    generator.portamentoEnabled = portamento

    generator.isNoteActive = true
    lastFrequency = frequency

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
      lastStopTime = System.currentTimeMillis()
      generator.isNoteActive = false
    }
  }

  override fun getLatencyMs(): Long {
    val track = audioTrack ?: return 0
    return try {
      // AudioTrack.getLatency() is a hidden method that returns the latency in ms.
      val method = track.javaClass.getMethod("getLatency")
      (method.invoke(track) as Int).toLong()
    } catch (e: Exception) {
      // Fallback: estimate from buffer size
      (track.bufferSizeInFrames * 1000L) / SAMPLE_RATE
    }
  }
}
