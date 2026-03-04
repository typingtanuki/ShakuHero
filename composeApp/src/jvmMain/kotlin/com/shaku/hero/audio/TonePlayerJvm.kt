package com.shaku.hero.audio

import java.util.concurrent.CopyOnWriteArrayList
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine
import kotlin.concurrent.thread

/**
 * JVM implementation of TonePlayer that allows overlapping notes.
 * Each note is played in its own thread and uses its own SourceDataLine.
 * There is no global stop; each note plays to completion.
 */
class TonePlayerJvm : TonePlayer {
    // Optionally keep track of active notes if you want to add a stop-all feature in the future
    private val activeNotes = CopyOnWriteArrayList<Thread>()

    override fun playTone(
        frequency: Float,
        durationMs: Long,
        volume: Float,
    ) {
        val noteThread =
            thread(start = true, isDaemon = true) {
                try {
                    val sampleRate = 44100
                    val numSamples = (durationMs * sampleRate / 1000).toInt()
                    val buffer = ByteArray(numSamples * 2) // 16-bit PCM, mono

                    // Envelope parameters (in seconds)
                    val attackTime = 0.02
                    val releaseTime = 0.08
                    val durationSec = durationMs / 1000.0

                    for (i in 0 until numSamples) {
                        val time = i.toDouble() / sampleRate

                        // Envelope: attack, sustain, release
                        val envelope =
                            when {
                                time < attackTime -> time / attackTime
                                time > durationSec - releaseTime -> (durationSec - time) / releaseTime
                                else -> 1.0
                            }.coerceIn(0.0, 1.0)

                        // Sine wave (can be extended for harmonics/effects)
                        val sample = kotlin.math.sin(2.0 * Math.PI * frequency * time)
                        val amplitude = (Short.MAX_VALUE * volume * envelope).toInt()
                        val value =
                            (amplitude * sample).toInt()
                                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())

                        // Little endian
                        buffer[i * 2] = (value and 0xFF).toByte()
                        buffer[i * 2 + 1] = ((value shr 8) and 0xFF).toByte()
                    }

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

                    val line: SourceDataLine = AudioSystem.getSourceDataLine(format)
                    line.open(format)
                    line.start()
                    line.write(buffer, 0, buffer.size)
                    line.drain()
                    line.stop()
                    line.close()
                } catch (e: Exception) {
                    // Ignore playback errors for now
                } finally {
                    activeNotes.remove(Thread.currentThread())
                }
            }
        activeNotes.add(noteThread)
    }

    override fun stopTone() {
        // No-op: Each note plays to completion. Optionally implement stop-all in the future.
    }
}
