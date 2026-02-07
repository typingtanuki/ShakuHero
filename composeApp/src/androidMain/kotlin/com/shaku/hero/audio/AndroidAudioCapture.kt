package com.shaku.hero.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Android implementation of AudioCapture
 */
class AndroidAudioCapture(private val context: Context) : AudioCapture {
    
    private val _audioSamples = MutableSharedFlow<AudioCapture.AudioSample>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val audioSamples: SharedFlow<AudioCapture.AudioSample> = _audioSamples.asSharedFlow()
    
    private val _captureState = MutableStateFlow<AudioCapture.CaptureState>(AudioCapture.CaptureState.IDLE)
    override val captureState: StateFlow<AudioCapture.CaptureState> = _captureState.asStateFlow()
    
    private var audioRecord: AudioRecord? = null
    private var captureJob: Job? = null
    private var captureScope: CoroutineScope? = null
    private var bufferSize: Int = 1024
    private var sampleRate: Int = 44100
    
    override suspend fun startCapture(sampleRate: Int, bufferSize: Int): Boolean {
        return withContext(Dispatchers.IO) {
            if (_captureState.value != AudioCapture.CaptureState.IDLE) {
                return@withContext false
            }
            
            this@AndroidAudioCapture.sampleRate = sampleRate
            this@AndroidAudioCapture.bufferSize = bufferSize
            
            _captureState.value = AudioCapture.CaptureState.STARTING
            
            try {
                // Calculate minimum buffer size
                val minBufferSize = AudioRecord.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_FLOAT
                )
                
                if (minBufferSize == AudioRecord.ERROR_BAD_VALUE || minBufferSize == AudioRecord.ERROR) {
                    _captureState.value = AudioCapture.CaptureState.ERROR
                    return@withContext false
                }
                
                // Use the larger of requested buffer size or minimum required
                val actualBufferSize = maxOf(bufferSize, minBufferSize)
                
                audioRecord = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_FLOAT,
                    actualBufferSize
                )
                
                if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                    _captureState.value = AudioCapture.CaptureState.ERROR
                    return@withContext false
                }
                
                audioRecord?.startRecording()
                
                if (audioRecord?.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    _captureState.value = AudioCapture.CaptureState.ERROR
                    return@withContext false
                }
                
                _captureState.value = AudioCapture.CaptureState.CAPTURING
                
                // Start capture coroutine
                captureScope = CoroutineScope(Dispatchers.IO)
                captureJob = captureScope?.launch {
                    captureAudio(actualBufferSize)
                }
                
                true
                
            } catch (e: Exception) {
                _captureState.value = AudioCapture.CaptureState.ERROR
                e.printStackTrace()
                false
            }
        }
    }
    
    override suspend fun stopCapture() {
        withContext(Dispatchers.IO) {
            if (_captureState.value == AudioCapture.CaptureState.IDLE) {
                return@withContext
            }
            
            _captureState.value = AudioCapture.CaptureState.STOPPING
            
            captureJob?.cancel()
            captureJob = null
            
            audioRecord?.apply {
                if (state == AudioRecord.STATE_INITIALIZED) {
                    stop()
                    release()
                }
            }
            audioRecord = null
            
            captureScope = null
            
            _captureState.value = AudioCapture.CaptureState.IDLE
        }
    }
    
    override suspend fun hasMicrophonePermission(): Boolean {
        return withContext(Dispatchers.IO) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        }
    }
    
    override suspend fun requestMicrophonePermission(): Boolean {
        // Note: Actual permission request should be handled by the Activity/Fragment
        // This is just a placeholder that checks current permission state
        return hasMicrophonePermission()
    }
    
    override fun release() {
        if (_captureState.value != AudioCapture.CaptureState.IDLE) {
            // Stop capture if running
            CoroutineScope(Dispatchers.IO).launch {
                stopCapture()
            }
        }
    }
    
    private suspend fun captureAudio(bufferSize: Int) {
        val audioBuffer = FloatArray(bufferSize)
        
        while (_captureState.value == AudioCapture.CaptureState.CAPTURING) {
            val bytesRead = audioRecord?.read(audioBuffer, 0, bufferSize, AudioRecord.READ_BLOCKING) ?: 0
            
            if (bytesRead > 0) {
                val timestamp = System.currentTimeMillis()
                val sample = AudioCapture.AudioSample(
                    samples = audioBuffer.copyOf(bytesRead),
                    sampleRate = sampleRate,
                    timestamp = timestamp
                )
                _audioSamples.emit(sample)
            }
        }
    }
}