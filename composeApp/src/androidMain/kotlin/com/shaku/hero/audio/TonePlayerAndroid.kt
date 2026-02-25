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

                // Envelope parameters (in seconds)
                val attackTime = 0.02
                val releaseTime = 0.08
                val durationSec = durationMs / 1000.0

                // Generate flute-like samples
                for (i in 0 until numSamples) {
                    val time = i.toDouble() / sampleRate

                    // Envelope calculation
                    val envelope = when {
                        time < attackTime -> time / attackTime // Attack
                        time > durationSec - releaseTime -> (durationSec - time) / releaseTime // Release
                        else -> 1.0 // Sustain
                    }.coerceIn(0.0, 1.0)

                    // Harmonics (flute: mostly fundamental, a bit of 2nd and 3rd)
                    val fundamental = kotlin.math.sin(2.0 * Math.PI * frequency * time)
                    val secondHarmonic = 0.15 * kotlin.math.sin(2.0 * Math.PI * frequency * 2 * time)
                    val thirdHarmonic = 0.07 * kotlin.math.sin(2.0 * Math.PI * frequency * 3 * time)

                    // Subtle vibrato (5 Hz)
                    val vibrato = 0.003 * kotlin.math.sin(2.0 * Math.PI * 5 * time)

                    val sample = (fundamental + secondHarmonic + thirdHarmonic) * (1.0 + vibrato)
                    val amplitude = (Short.MAX_VALUE * volume * envelope).toInt()
                    val value = (amplitude * sample).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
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
