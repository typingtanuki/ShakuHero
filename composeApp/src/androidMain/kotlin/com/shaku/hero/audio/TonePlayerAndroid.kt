package com.shaku.hero.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

class TonePlayerAndroid : TonePlayer {
    private val sampleRate = 44100
    private var audioTrack: AudioTrack? = null
    private val generator = ToneGenerator(sampleRate.toFloat())

    @Volatile
    private var isRunning = true

    private val audioThread =
        Thread { runAudioLoop() }.apply {
            name = "TonePlayerAndroidThread"
            priority = Thread.MAX_PRIORITY
        }

    init {
        audioThread.start()
    }

    private fun runAudioLoop() {
        val minBufSize =
            AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )

        audioTrack =
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build(),
                )
                .setBufferSizeInBytes(minBufSize)
                .build()

        val track = audioTrack ?: return
        track.play()

        val chunkSize = 128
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
        } catch (e: Exception) {}
    }

    override fun playTone(
        frequency: Float,
        durationMs: Long,
        volume: Float,
    ) {
        generator.targetFrequency = frequency
        generator.targetVolume = volume
        generator.isNoteActive = true

        if (durationMs > 0) {
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                if (generator.targetFrequency == frequency) {
                    generator.isNoteActive = false
                }
            }, durationMs)
        }
    }

    override fun stopTone() {
        generator.isNoteActive = false
    }

    fun release() {
        isRunning = false
    }
}
