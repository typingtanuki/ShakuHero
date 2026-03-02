package com.shaku.hero.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

/**
 * TonePlayer implementation for Android using AudioTrack for low-latency audio playback.
 * Supports start/stop and pushing new notes with low latency.
 */
class TonePlayerAndroid : TonePlayer {
    
    private var audioTrack: AudioTrack? = null
    private val handlerThread = HandlerThread("TonePlayerAndroidThread").apply { start() }
    private val handler = Handler(handlerThread.looper)
    private var isPlaying = false
    
    // Buffer for audio data
    private val bufferSize = AudioTrack.getMinBufferSize(
        44100,
        AudioFormat.CHANNEL_OUT_MONO,
        AudioFormat.ENCODING_PCM_16BIT
    )
    private val audioBuffer = ByteArray(bufferSize * 2) // Double buffer for safety
    
    override fun playTone(
        frequency: Float,
        durationMs: Long,
        volume: Float
    ) {
        if (!isPlaying) {
            startPlayback()
        }
        
        handler.post {
            generateTone(frequency, durationMs, volume)
        }
    }
    
    override fun stopTone() {
        handler.post {
            isPlaying = false
            audioTrack?.stop()
            audioTrack?.release()
            audioTrack = null
            Log.i("TonePlayerAndroid", "Stopped playback")
        }
    }
    
    private fun startPlayback() {
        if (isPlaying) return
        
        val audioFormat = AudioFormat.Builder()
            .setSampleRate(44100)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .build()
        
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        
        audioTrack = AudioTrack.Builder()
            .setAudioAttributes(audioAttributes)
            .setAudioFormat(audioFormat)
            .setBufferSizeInBytes(bufferSize * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        
        audioTrack?.play()
        isPlaying = true
        Log.i("TonePlayerAndroid", "Started playback")
    }
    
    private fun generateTone(frequency: Float, durationMs: Long, volume: Float) {
        val sampleRate = 44100
        val numSamples = (durationMs * sampleRate / 1000).toInt()
        if (numSamples <= 0 || !isPlaying) return
        
        val attackTime = 0.01
        val releaseTime = 0.04
        val durationSec = durationMs / 1000.0
        
        // Generate tone data
        for (i in 0 until numSamples) {
            val time = i.toDouble() / sampleRate
            val envelope = when {
                time < attackTime -> time / attackTime
                time > durationSec - releaseTime -> (durationSec - time) / releaseTime
                else -> 1.0
            }.coerceIn(0.0, 1.0)
            
            val sample = sin(2.0 * PI * frequency * time)
            val amplitude = (Short.MAX_VALUE * volume * envelope).toInt()
            val value = (amplitude * sample).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            
            // Little endian
            audioBuffer[i * 2] = (value and 0xFF).toByte()
            audioBuffer[i * 2 + 1] = ((value shr 8) and 0xFF).toByte()
        }
        
        // Write to AudioTrack in chunks
        var offset = 0
        while (offset < numSamples * 2 && isPlaying) {
            val chunkSize = minOf(numSamples * 2 - offset, bufferSize)
            audioTrack?.write(audioBuffer, offset, chunkSize)
            offset += chunkSize
        }
    }
    
    /**
     * Release resources when done.
     */
    fun release() {
        Log.i("TonePlayerAndroid", "Releasing resources")
        stopTone()
        handlerThread.quitSafely()
    }
}