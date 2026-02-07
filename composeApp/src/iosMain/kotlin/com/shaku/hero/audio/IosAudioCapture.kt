package com.shaku.hero.audio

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
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayAndRecord
import platform.AVFAudio.AVAudioSessionModeDefault
import platform.AVFAudio.AVAudioSessionRecordPermission
import platform.AVFAudio.AVAudioSessionRouteChangeNotification
import platform.AVFAudio.AVAudioSessionSharedInstance
import platform.CoreAudioKit.AVAudioEngine
import platform.CoreAudioKit.AVAudioInputNode
import platform.CoreAudioKit.AVAudioNode
import platform.CoreAudioKit.AVAudioPcmBuffer
import platform.CoreAudioKit.AVAudioSession
import platform.CoreAudioKit.AVAudioSessionCategoryPlayAndRecord
import platform.CoreAudioKit.AVAudioSessionModeDefault
import platform.CoreAudioKit.AVAudioSessionRecordPermission
import platform.CoreAudioKit.AVAudioSessionRouteChangeNotification
import platform.CoreAudioKit.AVAudioSessionSharedInstance
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSSelectorFromString
import platform.Foundation.NSThread
import platform.Foundation.NSNotification
import platform.Foundation.NSObject
import platform.Foundation.NSTimeInterval
import platform.Foundation.NSRunLoop
import platform.Foundation.NSDefaultRunLoopMode
import platform.darwin.NSObject
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_async

/**
 * iOS implementation of AudioCapture
 */
class IosAudioCapture : AudioCapture {
    
    private val _audioSamples = MutableSharedFlow<AudioCapture.AudioSample>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val audioSamples: SharedFlow<AudioCapture.AudioSample> = _audioSamples.asSharedFlow()
    
    private val _captureState = MutableStateFlow<AudioCapture.CaptureState>(AudioCapture.CaptureState.IDLE)
    override val captureState: StateFlow<AudioCapture.CaptureState> = _captureState.asStateFlow()
    
    private var audioEngine: AVAudioEngine? = null
    private var captureJob: Job? = null
    private var captureScope: CoroutineScope? = null
    private var bufferSize: Int = 1024
    private var sampleRate: Int = 44100
    
    override suspend fun startCapture(sampleRate: Int, bufferSize: Int): Boolean {
        return withContext(Dispatchers.IO) {
            if (_captureState.value != AudioCapture.CaptureState.IDLE) {
                return@withContext false
            }
            
            this@IosAudioCapture.sampleRate = sampleRate
            this@IosAudioCapture.bufferSize = bufferSize
            
            _captureState.value = AudioCapture.CaptureState.STARTING
            
            try {
                // Configure audio session
                val audioSession = AVAudioSessionSharedInstance()
                
                // Request record permission
                val permission = audioSession.recordPermission()
                if (permission != AVAudioSessionRecordPermission.Granted) {
                    _captureState.value = AudioCapture.CaptureState.ERROR
                    return@withContext false
                }
                
                // Set audio session category
                try {
                    audioSession.setCategory(
                        AVAudioSessionCategoryPlayAndRecord,
                        mode = AVAudioSessionModeDefault,
                        options = null,
                        error = null
                    )
                    audioSession.setActive(true, error = null)
                } catch (e: Exception) {
                    _captureState.value = AudioCapture.CaptureState.ERROR
                    return@withContext false
                }
                
                // Create audio engine
                audioEngine = AVAudioEngine()
                val inputNode = audioEngine?.inputNode ?: run {
                    _captureState.value = AudioCapture.CaptureState.ERROR
                    return@withContext false
                }
                
                // Install tap on input node
                val format = inputNode.outputFormatForBus(0)
                val sampleRate = format.sampleRate.toInt()
                
                inputNode.installTapOnBus(
                    bus = 0,
                    bufferSize = bufferSize.toUInt(),
                    format = format
                ) { buffer, _ ->
                    // Convert AVAudioPcmBuffer to FloatArray
                    val audioBuffer = FloatArray(buffer.frameLength.toInt())
                    val floatChannelData = buffer.floatChannelData
                    if (floatChannelData != null) {
                        val channelData = floatChannelData[0]
                        if (channelData != null) {
                            for (i in 0 until buffer.frameLength.toInt()) {
                                audioBuffer[i] = channelData[i]
                            }
                        }
                    }
                    
                    val timestamp = (NSTimeInterval.since1970() * 1000).toLong()
                    val sample = AudioCapture.AudioSample(
                        samples = audioBuffer,
                        sampleRate = sampleRate,
                        timestamp = timestamp
                    )
                    
                    // Emit sample on main thread to avoid threading issues
                    dispatch_async(dispatch_get_main_queue()) {
                        captureScope?.launch {
                            _audioSamples.emit(sample)
                        }
                    }
                }
                
                // Start audio engine
                try {
                    audioEngine?.prepare()
                    if (!audioEngine?.startAndReturnError(null)!!) {
                        _captureState.value = AudioCapture.CaptureState.ERROR
                        return@withContext false
                    }
                } catch (e: Exception) {
                    _captureState.value = AudioCapture.CaptureState.ERROR
                    return@withContext false
                }
                
                _captureState.value = AudioCapture.CaptureState.CAPTURING
                
                // Start capture coroutine (mostly for state management)
                captureScope = CoroutineScope(Dispatchers.IO)
                captureJob = captureScope?.launch {
                    // Just keep the coroutine alive while capturing
                    while (_captureState.value == AudioCapture.CaptureState.CAPTURING) {
                        delay(100)
                    }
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
            
            audioEngine?.apply {
                stop()
                inputNode?.removeTapOnBus(0)
            }
            audioEngine = null
            
            // Deactivate audio session
            try {
                AVAudioSessionSharedInstance().setActive(false, error = null)
            } catch (e: Exception) {
                // Ignore errors when deactivating
            }
            
            captureScope = null
            
            _captureState.value = AudioCapture.CaptureState.IDLE
        }
    }
    
    override suspend fun hasMicrophonePermission(): Boolean {
        return withContext(Dispatchers.IO) {
            val audioSession = AVAudioSessionSharedInstance()
            audioSession.recordPermission() == AVAudioSessionRecordPermission.Granted
        }
    }
    
    override suspend fun requestMicrophonePermission(): Boolean {
        return withContext(Dispatchers.IO) {
            val audioSession = AVAudioSessionSharedInstance()
            audioSession.requestRecordPermission { granted ->
                // This callback is called on the main thread
                if (granted) {
                    _captureState.value = AudioCapture.CaptureState.IDLE
                } else {
                    _captureState.value = AudioCapture.CaptureState.ERROR
                }
            }
            
            // Wait a bit for the permission dialog to complete
            delay(500)
            
            // Check the current permission state
            audioSession.recordPermission() == AVAudioSessionRecordPermission.Granted
        }
    }
    
    override fun release() {
        if (_captureState.value != AudioCapture.CaptureState.IDLE) {
            // Stop capture if running
            CoroutineScope(Dispatchers.IO).launch {
                stopCapture()
            }
        }
    }
}