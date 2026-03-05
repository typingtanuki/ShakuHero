package com.shaku.hero.audio

import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine
import kotlin.concurrent.thread

/**
 * Low-latency JVM tone player using a single pre-allocated SourceDataLine.
 * Notes are queued and played back-to-back with minimal latency.
 */
class LowLatencyTonePlayerJvm : AbstractLowLatencyTonePlayer() {
    private var audioLine: SourceDataLine? = null
    private var audioThread: Thread? = null
    private val bufferSize = 4096
    private val audioBuffer = ByteArray(bufferSize * 2)
    private var isRunning = false

    override fun renderAudio(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        if (!isRunning) {
            startAudioEngine()
        }

        synchronized(audioBuffer) {
            // Copy data to our buffer in chunks
            var bytesCopied = 0
            while (bytesCopied < length) {
                val chunkSize = minOf(length - bytesCopied, bufferSize)
                System.arraycopy(buffer, offset + bytesCopied, audioBuffer, 0, chunkSize)
                bytesCopied += chunkSize
            }
            return bytesCopied
        }
    }

    private fun startAudioEngine() {
        if (isRunning) return

        isRunning = true
        val format =
            AudioFormat(
                44100f,
                // bits per sample
                16,
                // mono
                1,
                // signed
                true,
                // little endian
                false,
            )

        audioLine = AudioSystem.getSourceDataLine(format)
        audioLine?.open(format, bufferSize * 2)
        audioLine?.start()

        audioThread =
            thread(start = true, isDaemon = true) {
                try {
                    while (isRunning) {
                        val bytesRead =
                            synchronized(audioBuffer) {
                                if (audioBuffer[0] != 0.toByte()) {
                                    // We have data to play
                                    val chunkSize = minOf(bufferSize, audioBuffer.size)
                                    val temp = ByteArray(chunkSize)
                                    System.arraycopy(audioBuffer, 0, temp, 0, chunkSize)
                                    System.arraycopy(
                                        audioBuffer,
                                        chunkSize,
                                        audioBuffer,
                                        0,
                                        audioBuffer.size - chunkSize,
                                    )
                                    val zeros = ByteArray(audioBuffer.size - chunkSize)
                                    System.arraycopy(zeros, 0, audioBuffer, audioBuffer.size - chunkSize, zeros.size)
                                    chunkSize
                                } else {
                                    // Fill with silence
                                    bufferSize
                                }
                            }
                        if (bytesRead > 0) {
                            audioLine?.write(audioBuffer, 0, bytesRead)
                        } else {
                            Thread.sleep(1)
                        }
                    }
                } catch (e: Exception) {
                    // Ignore playback errors
                } finally {
                    cleanup()
                }
            }
    }

    private fun cleanup() {
        isRunning = false
        audioLine?.drain()
        audioLine?.stop()
        audioLine?.close()
        audioLine = null
        audioThread = null
    }

    override fun stop() {
        super.stop()
        cleanup()
    }
}
