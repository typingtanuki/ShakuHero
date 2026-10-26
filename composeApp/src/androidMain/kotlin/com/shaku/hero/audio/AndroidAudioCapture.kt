package com.shaku.hero.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

/**
 * Android implementation of AudioCapture
 */
class AndroidAudioCapture(
  private val context: Context,
) : AudioCapture {
  private val _audioSamples =
    MutableSharedFlow<AudioCapture.AudioSample>(
      extraBufferCapacity = 1,
      onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
  override val audioSamples: SharedFlow<AudioCapture.AudioSample> = _audioSamples.asSharedFlow()

  private val _captureState = MutableStateFlow(AudioCapture.CaptureState.IDLE)
  private val lifecycleMutex = Mutex()
  private val audioRecordLock = Any()
  override val captureState: StateFlow<AudioCapture.CaptureState> = _captureState.asStateFlow()

  @Volatile
  private var audioSampleObserver: ((AudioCapture.AudioSample) -> Unit)? = null

  private var audioRecord: AudioRecord? = null
  private var captureJob: Job? = null
  private var captureScope: CoroutineScope? = null
  private var bufferSize: Int = 1024
  private var sampleRate: Int = 44100

  override fun setAudioSampleObserver(observer: ((AudioCapture.AudioSample) -> Unit)?) {
    audioSampleObserver = observer
  }

  override suspend fun startCapture(
    sampleRate: Int,
    bufferSize: Int,
  ): Boolean {
    lifecycleMutex.lock()
    try {
      if (_captureState.value == AudioCapture.CaptureState.ERROR) {
        stopCaptureLocked()
      }
      return withContext(Dispatchers.IO) {
        if (_captureState.value != AudioCapture.CaptureState.IDLE) {
          return@withContext false
        }

        _captureState.value = AudioCapture.CaptureState.STARTING

        try {
          // Calculate minimum buffer size
          val minBufferSize =
            AudioRecord.getMinBufferSize(
              sampleRate,
              AudioFormat.CHANNEL_IN_MONO,
              AudioFormat.ENCODING_PCM_FLOAT,
            )

          if (minBufferSize == AudioRecord.ERROR_BAD_VALUE || minBufferSize == AudioRecord.ERROR) {
            _captureState.value = AudioCapture.CaptureState.ERROR
            return@withContext false
          }

          val bytesPerSample = 4
          val minBufferSizeFrames = ((minBufferSize + bytesPerSample - 1) / bytesPerSample).coerceAtLeast(1)
          val actualBufferSizeFrames = maxOf(bufferSize, minBufferSizeFrames)
          val actualBufferSizeBytes = maxOf(minBufferSize, actualBufferSizeFrames * bytesPerSample)

          audioRecord =
            AudioRecord(
              MediaRecorder.AudioSource.MIC,
              sampleRate,
              AudioFormat.CHANNEL_IN_MONO,
              AudioFormat.ENCODING_PCM_FLOAT,
              actualBufferSizeBytes,
            )

          if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
            releaseAudioRecord()
            _captureState.value = AudioCapture.CaptureState.ERROR
            return@withContext false
          }

          this@AndroidAudioCapture.sampleRate = audioRecord?.sampleRate ?: sampleRate
          this@AndroidAudioCapture.bufferSize = actualBufferSizeFrames

          audioRecord?.startRecording()

          if (audioRecord?.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            releaseAudioRecord()
            _captureState.value = AudioCapture.CaptureState.ERROR
            return@withContext false
          }

          _captureState.value = AudioCapture.CaptureState.CAPTURING

          // Start capture coroutine
          captureScope = CoroutineScope(Dispatchers.IO)
          captureJob =
            captureScope?.launch {
              captureAudio(actualBufferSizeFrames)
            }

          true
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          releaseAudioRecord()
          _captureState.value = AudioCapture.CaptureState.ERROR
          e.printStackTrace()
          false
        }
      }
    } catch (e: CancellationException) {
      withContext(NonCancellable) { stopCaptureLocked() }
      throw e
    } finally {
      lifecycleMutex.unlock()
    }
  }

  override suspend fun stopCapture() {
    lifecycleMutex.lock()
    try {
      stopCaptureLocked()
    } finally {
      lifecycleMutex.unlock()
    }
  }

  private suspend fun stopCaptureLocked() {
    withContext(NonCancellable) {
      withContext(Dispatchers.IO) {
        if (_captureState.value == AudioCapture.CaptureState.IDLE) {
          return@withContext
        }

        synchronized(audioRecordLock) {
          _captureState.value = AudioCapture.CaptureState.STOPPING
        }

        val job = captureJob
        try {
          job?.cancel()
          synchronized(audioRecordLock) {
            stopRecording()
          }
          job?.join()
        } finally {
          captureJob = null
          try {
            synchronized(audioRecordLock) {
              releaseAudioRecord()
            }
          } finally {
            audioRecord = null
            captureScope = null
            _captureState.value = AudioCapture.CaptureState.IDLE
          }
        }
      }
    }
  }

  private fun stopRecording() {
    audioRecord?.let { record ->
      if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
        try {
          record.stop()
        } catch (_: Exception) {
        }
      }
    }
  }

  private fun releaseAudioRecord() {
    audioRecord?.let { record ->
      try {
        record.release()
      } catch (_: Exception) {
      }
    }
    audioRecord = null
  }

  override suspend fun hasMicrophonePermission(): Boolean =
    withContext(Dispatchers.IO) {
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO,
      ) == PackageManager.PERMISSION_GRANTED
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
      val framesRead =
        audioRecord?.read(audioBuffer, 0, bufferSize, AudioRecord.READ_BLOCKING)
          ?: AudioRecord.ERROR_INVALID_OPERATION

      val readFailed =
        handleAudioReadFailure(framesRead) {
          synchronized(audioRecordLock) {
            if (_captureState.compareAndSet(AudioCapture.CaptureState.CAPTURING, AudioCapture.CaptureState.ERROR)) {
              releaseAudioRecord()
            }
          }
        }
      if (readFailed) break

      if (framesRead > 0) {
        val timestamp = System.currentTimeMillis()
        val sample =
          AudioCapture.AudioSample(
            samples = audioBuffer.copyOf(framesRead),
            sampleRate = sampleRate,
            timestamp = timestamp,
          )
        audioSampleObserver?.invoke(sample)
        _audioSamples.emit(sample)
      }
    }
  }
}
