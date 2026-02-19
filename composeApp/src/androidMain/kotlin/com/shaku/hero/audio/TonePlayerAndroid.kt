package com.shaku.hero.audio

import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlin.concurrent.thread

/**
 * Android implementation of TonePlayer using AudioTrack for sine wave playback.
 */
class TonePlayerAndroid : TonePlayer {
    @Volatile
    private var playThread: Thread? = null

    @Volatile
    private var audioTrack: AudioTrack? = null

    override fun playTone(
        frequency: Float,
        durationMs: Long,
        volume: Float,
    ) {
        stopTone() // Stop any previous tone

        playThread =
            thread(start = true) {
                val sampleRate = 44100
                val numSamples = (durationMs * sampleRate / 1000).toInt()
                val buffer = ShortArray(numSamples)

                // Generate sine wave samples
                for (i in 0 until numSamples) {
                    val time = i.toDouble() / sampleRate
                    val amplitude = (Short.MAX_VALUE * volume).toInt()
                    val value = (amplitude * kotlin.math.sin(2.0 * Math.PI * frequency * time)).toInt()
                    buffer[i] = value.toShort()
                }

                val minBufferSize =
                    AudioTrack.getMinBufferSize(
                        sampleRate,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                    )

                val track =
                    AudioTrack(
                        AudioManager.STREAM_MUSIC,
                        sampleRate,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        minBufferSize,
                        AudioTrack.MODE_STREAM,
                    )
                audioTrack = track

                try {
                    track.play()
                    track.write(buffer, 0, buffer.size)
                    track.stop()
                    track.release()
                } catch (e: Exception) {
                    // Ignore playback errors
                } finally {
                    audioTrack = null
                }
            }
    }

    override fun stopTone() {
        playThread?.interrupt()
        playThread = null
        audioTrack?.let {
            try {
                it.stop()
                it.release()
            } catch (_: Exception) {
            }
        }
        audioTrack = null
    }
}
