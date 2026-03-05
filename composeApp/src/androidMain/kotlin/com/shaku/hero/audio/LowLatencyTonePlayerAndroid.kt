package com.shaku.hero.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.util.Log

/**
 * Low-latency Android tone player using AudioTrack with STREAM_MUSIC mode.
 * Uses a single pre-allocated AudioTrack for minimal latency.
 */
class LowLatencyTonePlayerAndroid : AbstractLowLatencyTonePlayer() {
    private var audioTrack: AudioTrack? = null
    private val bufferSize = 4096
    private val audioBuffer = ByteArray(bufferSize * 2)
    private var isRunning = false

    init {
        // Initialize with silence to avoid clicks
        for (i in audioBuffer.indices) {
            audioBuffer[i] = 0
        }
    }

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
        val sampleRate = 44100
        val channelConfig = AudioFormat.CHANNEL_OUT_MONO
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT

        val minBufferSize =
            AudioTrack.getMinBufferSize(
                sampleRate,
                channelConfig,
                audioFormat,
            )

        val bufferSize =
            maxOf(minBufferSize, this.bufferSize * 2)

        val audioAttributes =
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()

        audioTrack =
            AudioTrack(
                AudioManager.STREAM_MUSIC,
                sampleRate,
                channelConfig,
                audioFormat,
                bufferSize,
                AudioTrack.MODE_STREAM,
            )

        audioTrack?.play()

        Thread {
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
                        audioTrack?.write(audioBuffer, 0, bytesRead)
                    } else {
                        Thread.sleep(1)
                    }
                }
            } catch (e: Exception) {
                Log.e("LowLatencyTonePlayerAndroid", "Audio thread error: ${e.message}", e)
            } finally {
                cleanup()
            }
        }.start()
    }

    private fun cleanup() {
        isRunning = false
        audioTrack?.stop()
        audioTrack?.release()
        audioTrack = null
    }

    override fun stop() {
        super.stop()
        cleanup()
    }
}
