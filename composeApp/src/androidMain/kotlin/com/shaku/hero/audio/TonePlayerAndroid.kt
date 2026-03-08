package com.shaku.hero.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import kotlin.math.PI
import kotlin.math.sin

class TonePlayerAndroid : TonePlayer {
    private val sampleRate = 44100
    private var audioTrack: AudioTrack? = null

    @Volatile private var targetFrequency = 0f

    @Volatile private var targetVolume = 0f

    @Volatile private var isRunning = true

    @Volatile private var isNoteActive = false

    private var envelopeValue = 0f

    private val audioThread =
        Thread { runAudioLoop() }.apply {
            name = "ShakuhachiArticulated"
            priority = Thread.MAX_PRIORITY
        }

    init {
        audioThread.start()
    }

    private fun runAudioLoop() {
        // ... AudioTrack initialization same as before ...
        val minBufSize = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        audioTrack =
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build(),
                )
                .setBufferSizeInBytes(minBufSize)
                .build()
        audioTrack?.play()

        val chunkSize = 128
        val buffer = ShortArray(chunkSize)
        var phase = 0.0

        while (isRunning) {
            val vol = targetVolume

            for (i in 0 until chunkSize) {
                // 3. Envelope
                if (isNoteActive) {
                    envelopeValue = (envelopeValue + 0.01f).coerceAtMost(1f)
                } else {
                    envelopeValue = (envelopeValue - 0.005f).coerceAtLeast(0f)
                }

                if (envelopeValue > 0f) {
                    val signal = sin(phase) + 0.1 * sin(phase * 2.0)
                    buffer[i] = ((signal / 1.1) * envelopeValue * vol * Short.MAX_VALUE).toInt().toShort()

                    phase += 2.0 * Math.PI * targetFrequency / sampleRate
                    if (phase > 2.0 * Math.PI) phase -= 2.0 * Math.PI
                } else {
                    buffer[i] = 0
                }
            }
            audioTrack?.write(buffer, 0, chunkSize, AudioTrack.WRITE_BLOCKING)
        }
    }

    override fun playTone(
        frequency: Float,
        durationMs: Long,
        volume: Float,
    ) {
        targetFrequency = frequency
        targetVolume = volume
        isNoteActive = true

        if (durationMs > 0) {
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                if (targetFrequency == frequency) isNoteActive = false
            }, durationMs)
        }
    }

    override fun stopTone() {
    }
}
