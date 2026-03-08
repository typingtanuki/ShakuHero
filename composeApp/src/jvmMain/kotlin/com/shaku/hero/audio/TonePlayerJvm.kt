package com.shaku.hero.audio

import java.util.concurrent.atomic.AtomicBoolean
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine

/**
 * JVM implementation of TonePlayer using a single SourceDataLine with buffering.
 * Supports start/stop and low-latency note playback.
 */
class TonePlayerJvm : TonePlayer {
    private var sourceDataLine: SourceDataLine? = null
    private val isPlaying = AtomicBoolean(false)
    private val sampleRate = 44100

    override fun playTone(
        frequency: Float,
        durationMs: Long,
        volume: Float,
    ) {
        if (!isPlaying.get()) {
            startPlayback()
        }

        println("playTone ${frequency}Hz ${durationMs}ms ${volume}v")
        generateTone(frequency, durationMs, volume)
    }

    override fun stopTone() {
        isPlaying.set(false)
        sourceDataLine?.stop()
        sourceDataLine?.close()
        sourceDataLine = null
    }

    private fun startPlayback() {
        if (isPlaying.get()) return

        val format =
            AudioFormat(
                sampleRate.toFloat(),
                // bits per sample
                16,
                // mono
                1,
                // signed
                true,
                // little endian
                false,
            )

        sourceDataLine =
            AudioSystem.getSourceDataLine(format).apply {
                open(format)
                start()
            }
        isPlaying.set(true)
    }

    private fun generateTone(
        frequency: Float,
        durationMs: Long,
        volume: Float,
    ) {
        val numSamples = (durationMs * sampleRate / 1000).toInt()
        if (numSamples <= 0 || !isPlaying.get()) return

        // Create temporary buffer for this tone
        val toneBuffer = ByteArray(numSamples * 2)

        val attackTime = 0.02
        val releaseTime = 0.08
        val durationSec = durationMs / 1000.0

        // Generate tone data directly into buffer
        for (i in 0 until numSamples) {
            val time = i.toDouble() / sampleRate

            // Envelope: attack, sustain, release
            val envelope =
                when {
                    time < attackTime -> time / attackTime
                    time > durationSec - releaseTime -> (durationSec - time) / releaseTime
                    else -> 1.0
                }.coerceIn(0.0, 1.0)

            // Sine wave
            val sample = kotlin.math.sin(2.0 * Math.PI * frequency * time)
            val amplitude = (Short.MAX_VALUE * volume * envelope).toInt()
            println("amplitude $amplitude")
            val value = (amplitude * sample).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            println("value $value")

            // Little endian
            toneBuffer[i * 2] = (value and 0xFF).toByte()
            toneBuffer[i * 2 + 1] = ((value shr 8) and 0xFF).toByte()
        }

        // Write to SourceDataLine
        println("Write")
        println(sourceDataLine)
        sourceDataLine?.write(toneBuffer, 0, numSamples * 2)
    }
}
