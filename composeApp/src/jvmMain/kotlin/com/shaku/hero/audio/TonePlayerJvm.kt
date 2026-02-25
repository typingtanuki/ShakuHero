package com.shaku.hero.audio

import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine
import kotlin.concurrent.thread

/**
 * Simple tone player for JVM using javax.sound.sampled.
 * Plays a sine wave at the given frequency and duration.
 */
class TonePlayerJvm : TonePlayer {
    @Volatile
    private var playThread: Thread? = null

    override fun playTone(
        frequency: Float,
        durationMs: Long,
        volume: Float,
    ) {
        stopTone() // Stop any previous tone

        playThread =
            thread(start = true) {
                try {
                    val sampleRate = 44100
                    val numSamples = (durationMs * sampleRate / 1000).toInt()
                    val buffer = ByteArray(numSamples * 2) // 16-bit audio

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

                        // Vibrato (slight frequency modulation)
                        val vibrato = 0.003 * kotlin.math.sin(2.0 * Math.PI * 5 * time) // 5 Hz vibrato

                        val sample = (fundamental + secondHarmonic + thirdHarmonic) * (1.0 + vibrato)
                        val amplitude = (Short.MAX_VALUE * volume * envelope).toInt()
                        val value = (amplitude * sample).toInt()

                        // Little endian
                        buffer[i * 2] = (value and 0xFF).toByte()
                        buffer[i * 2 + 1] = ((value shr 8) and 0xFF).toByte()
                    }

                    val format =
                        AudioFormat(
                            sampleRate.toFloat(),
                            16, // bits per sample
                            1, // mono
                            true, // signed
                            false, // little endian
                        )

                    val line: SourceDataLine = AudioSystem.getSourceDataLine(format)
                    line.open(format)
                    line.start()
                    line.write(buffer, 0, buffer.size)
                    line.drain()
                    line.stop()
                    line.close()
                } catch (e: InterruptedException) {
                    // Thread interrupted, stop playback
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
    }

    override fun stopTone() {
        playThread?.interrupt()
        playThread = null
    }
}
