package com.shaku.hero.audio

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.sin

/**
 * TonePlayer implementation for Android using SoundPool for low-latency, overlapping short notes.
 * Each note is generated as PCM data, loaded into SoundPool, played, and unloaded after playback.
 *
 * To use this class, you must call [init] with an Android [Context] before playing any tones.
 */
class TonePlayerAndroid : TonePlayer {
    companion object {
        // SoundPool requires a Context to load sounds from memory.
        private var appContext: Context? = null

        /**
         * Initialize the TonePlayerAndroid with a Context.
         * This must be called before using playTone().
         */
        fun init(context: Context) {
            appContext = context.applicationContext
            Log.i("TonePlayerAndroid", "Initialized with context: $appContext")
        }
    }

    // SoundPool setup
    private val soundPool: SoundPool =
        SoundPool.Builder()
            .setMaxStreams(8)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .build()

    // HandlerThread for background work (generation/loading/unloading)
    private val handlerThread = HandlerThread("TonePlayerAndroidThread").apply { start() }
    private val handler = Handler(handlerThread.looper)

    // Track loaded sound IDs to unload after playback
    private val loadedSounds = ConcurrentHashMap<Int, Unit>()

    override fun playTone(
        frequency: Float,
        durationMs: Long,
        volume: Float,
    ) {
        val context = appContext
        if (context == null) {
            Log.e("TonePlayerAndroid", "playTone called before initialization!")
            throw IllegalStateException("TonePlayerAndroid not initialized. Call TonePlayerAndroid.init(context) first.")
        }

        Log.i("TonePlayerAndroid", "playTone: freq=$frequency, durationMs=$durationMs, volume=$volume")

        // Generate and play in background
        handler.post {
            try {
                val sampleRate = 44100
                val numSamples = (durationMs * sampleRate / 1000).toInt()
                if (numSamples <= 0) {
                    Log.w("TonePlayerAndroid", "Tone duration too short, numSamples=$numSamples")
                    return@post
                }

                Log.d("TonePlayerAndroid", "Generating PCM buffer: numSamples=$numSamples")
                val buffer = ShortArray(numSamples)
                val attackTime = 0.01
                val releaseTime = 0.04
                val durationSec = durationMs / 1000.0

                for (i in 0 until numSamples) {
                    val time = i.toDouble() / sampleRate
                    val envelope =
                        when {
                            time < attackTime -> time / attackTime
                            time > durationSec - releaseTime -> (durationSec - time) / releaseTime
                            else -> 1.0
                        }.coerceIn(0.0, 1.0)
                    val sample = sin(2.0 * PI * frequency * time)
                    val amplitude = (Short.MAX_VALUE * volume * envelope).toInt()
                    buffer[i] =
                        (amplitude * sample).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            .toShort()
                }

                val byteBuffer =
                    ByteBuffer.allocate(buffer.size * 2)
                        .order(ByteOrder.LITTLE_ENDIAN)
                for (s in buffer) {
                    byteBuffer.putShort(s)
                }
                val pcmData = byteBuffer.array()
                Log.d("TonePlayerAndroid", "PCM data size: ${pcmData.size}")

                val wavData = createWavFile(pcmData, sampleRate)
                Log.d("TonePlayerAndroid", "WAV data size: ${wavData.size}")

                val afd = MemoryAudioFile(wavData)
                val soundId = soundPool.load(afd, 1)
                loadedSounds[soundId] = Unit
                Log.i("TonePlayerAndroid", "SoundPool load: soundId=$soundId")

                soundPool.setOnLoadCompleteListener { _, id, status ->
                    Log.i("TonePlayerAndroid", "SoundPool onLoadComplete: id=$id, status=$status")
                    if (id == soundId && status == 0) {
                        val streamId = soundPool.play(soundId, volume, volume, 1, 0, 1.0f)
                        Log.i("TonePlayerAndroid", "SoundPool play: soundId=$soundId, streamId=$streamId")
                        handler.postDelayed({
                            soundPool.unload(soundId)
                            loadedSounds.remove(soundId)
                            Log.i("TonePlayerAndroid", "SoundPool unload: soundId=$soundId")
                        }, durationMs + 100)
                    } else if (status != 0) {
                        Log.e("TonePlayerAndroid", "SoundPool failed to load soundId=$id, status=$status")
                    }
                }
            } catch (e: Exception) {
                Log.e("TonePlayerAndroid", "Exception in playTone: ${e.message}", e)
            }
        }
    }

    override fun stopTone() {
        Log.i("TonePlayerAndroid", "stopTone called (no-op)")
        // No-op: Each note plays to completion. Optionally, call soundPool.autoPause() to stop all.
    }

    /**
     * Release resources when done.
     */
    fun release() {
        Log.i("TonePlayerAndroid", "Releasing resources")
        handlerThread.quitSafely()
        soundPool.release()
    }
}

/**
 * Helper class to provide PCM data to SoundPool as an AudioFileDescriptor.
 * This is a workaround for loading generated PCM data into SoundPool.
 */
private class MemoryAudioFile(
    wavData: ByteArray,
) : AssetFileDescriptor(
        createTempWavFile(wavData),
        0,
        wavData.size.toLong(),
    ) {
    companion object {
        private fun createTempWavFile(wavData: ByteArray): ParcelFileDescriptor {
            val tempFile = File.createTempFile("tone", ".wav")
            FileOutputStream(tempFile).use { it.write(wavData) }
            tempFile.deleteOnExit()
            return ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
        }
    }
}

/**
 * Utility to create a minimal WAV file from PCM 16-bit little-endian mono data.
 */
private fun createWavFile(
    pcmData: ByteArray,
    sampleRate: Int,
): ByteArray {
    val numChannels = 1
    val bitsPerSample = 16
    val byteRate = sampleRate * numChannels * bitsPerSample / 8
    val blockAlign = (numChannels * bitsPerSample / 8).toShort()
    val subChunk2Size = pcmData.size
    val chunkSize = 36 + subChunk2Size

    val header =
        ByteBuffer.allocate(44)
            .order(ByteOrder.LITTLE_ENDIAN)
    header.put("RIFF".toByteArray(Charsets.US_ASCII))
    header.putInt(chunkSize)
    header.put("WAVE".toByteArray(Charsets.US_ASCII))
    header.put("fmt ".toByteArray(Charsets.US_ASCII))
    header.putInt(16) // Subchunk1Size for PCM
    header.putShort(1) // AudioFormat PCM = 1
    header.putShort(numChannels.toShort())
    header.putInt(sampleRate)
    header.putInt(byteRate)
    header.putShort(blockAlign)
    header.putShort(bitsPerSample.toShort())
    header.put("data".toByteArray(Charsets.US_ASCII))
    header.putInt(subChunk2Size)

    return header.array() + pcmData
}
