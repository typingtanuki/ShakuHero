package com.shaku.hero.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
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

        private val audioThread =
            Thread {
                val minBufSize =
                    AudioTrack.getMinBufferSize(
                        SAMPLE_RATE,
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
                                .setSampleRate(SAMPLE_RATE)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .build(),
                        )
                        .setBufferSizeInBytes(minBufSize)
                        .build()

                val track = audioTrack ?: return@Thread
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
    ) {
        val now = System.currentTimeMillis()
        val isSameNote = abs(frequency - lastFrequency) < 0.1f
        val isRecent = (now - lastStopTime) < 300

        if (isSameNote && (generator.isNoteActive || isRecent)) {
            generator.triggerAtari()
        }

        generator.targetFrequency = frequency
        generator.targetVolume = volume
        generator.isNoteActive = true
        lastFrequency = frequency

        if (durationMs > 0) {
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                if (abs(generator.targetFrequency - frequency) < 0.1f) {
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

    fun release() {
        // Shared thread persists for app lifetime
    }
}
