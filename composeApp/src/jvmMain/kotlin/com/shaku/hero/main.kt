@file:Suppress("ktlint:standard:filename")

package com.shaku.hero

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.di.initKoin
import com.shaku.hero.ui.shakuHeroApp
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
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import shaku_hero.composeapp.generated.resources.Res
import shaku_hero.composeapp.generated.resources.logo
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.TargetDataLine

/**
 * Desktop implementation of AudioCapture for Linux testing
 * Uses javax.sound.sampled for real microphone input
 */
class DesktopAudioCapture : AudioCapture {
  private val _audioSamples =
    MutableSharedFlow<AudioCapture.AudioSample>(
      extraBufferCapacity = 1,
      onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
  override val audioSamples: SharedFlow<AudioCapture.AudioSample> = _audioSamples.asSharedFlow()

  private val _captureState = MutableStateFlow(AudioCapture.CaptureState.IDLE)
  override val captureState: StateFlow<AudioCapture.CaptureState> = _captureState.asStateFlow()

  @Volatile
  private var audioSampleObserver: ((AudioCapture.AudioSample) -> Unit)? = null

  internal var audioLineProvider: (DataLine.Info) -> TargetDataLine? =
    { info ->
      if (AudioSystem.isLineSupported(info)) {
        AudioSystem.getLine(info) as TargetDataLine
      } else {
        null
      }
    }
  private var audioLine: TargetDataLine? = null
  private var captureJob: Job? = null
  private var captureScope: CoroutineScope? = null
  private var bufferSize: Int = 1024
  private var sampleRate: Int = 44100
  private val captureLifecycleMutex = Mutex()

  override fun setAudioSampleObserver(observer: ((AudioCapture.AudioSample) -> Unit)?) {
    audioSampleObserver = observer
  }

  override suspend fun startCapture(
    sampleRate: Int,
    bufferSize: Int,
  ): Boolean {
    return captureLifecycleMutex.withLock {
      withContext(Dispatchers.IO) {
        if (_captureState.value == AudioCapture.CaptureState.ERROR) {
          stopCaptureLocked()
        }
        if (_captureState.value != AudioCapture.CaptureState.IDLE) {
          return@withContext false
        }

        this@DesktopAudioCapture.sampleRate = sampleRate
        this@DesktopAudioCapture.bufferSize = bufferSize

        _captureState.value = AudioCapture.CaptureState.STARTING

        try {
          val format =
            AudioFormat(
              sampleRate.toFloat(),
              16,
              1,
              true,
              false,
            )
          val dataLineInfo = DataLine.Info(TargetDataLine::class.java, format)
          val line = audioLineProvider(dataLineInfo)
          if (line == null) {
            _captureState.value = AudioCapture.CaptureState.ERROR
            return@withContext false
          }
          audioLine = line
          val bufferSizeBytes = bufferSize * format.frameSize
          audioLine?.open(format, bufferSizeBytes)
          audioLine?.start()

          _captureState.value = AudioCapture.CaptureState.CAPTURING

          captureScope = CoroutineScope(Dispatchers.IO)
          captureJob =
            captureScope?.launch {
              captureAudio()
            }

          true
        } catch (e: Exception) {
          e.printStackTrace()
          _captureState.value = AudioCapture.CaptureState.ERROR
          false
        }
      }
    }
  }

  override suspend fun stopCapture() {
    captureLifecycleMutex.withLock { stopCaptureLocked() }
  }

  private suspend fun stopCaptureLocked() {
    withContext(Dispatchers.IO) {
      if (_captureState.value == AudioCapture.CaptureState.IDLE) {
        return@withContext
      }

      _captureState.value = AudioCapture.CaptureState.STOPPING

      val captureJobToJoin = captureJob
      captureJob = null
      captureJobToJoin?.cancel()

      try {
        audioLine?.let { line ->
          if (line.isRunning) {
            try {
              line.stop()
            } catch (_: Exception) {
            }
          }
          try {
            line.close()
          } catch (_: Exception) {
          }
        }
        withContext(NonCancellable) { captureJobToJoin?.join() }
      } finally {
        audioLine = null
        captureScope = null
        _captureState.value = AudioCapture.CaptureState.IDLE
      }
    }
  }

  override suspend fun hasMicrophonePermission(): Boolean {
    return true // On desktop, we assume permission is granted
  }

  override suspend fun requestMicrophonePermission(): Boolean {
    return true // On desktop, we assume permission is granted
  }

  override fun release() {
    if (_captureState.value != AudioCapture.CaptureState.IDLE) {
      runBlocking {
        stopCapture()
      }
    }
  }

  private suspend fun captureAudio() {
    val bytesPerSample = 2
    val audioBuffer = ByteArray(bufferSize * bytesPerSample)
    val floatBuffer = FloatArray(bufferSize) // 16-bit samples -> 2 bytes per sample

    while (_captureState.value == AudioCapture.CaptureState.CAPTURING) {
      val bytesRead = audioLine?.read(audioBuffer, 0, audioBuffer.size) ?: 0

      if (bytesRead > 0) {
        val safeBytes = bytesRead - (bytesRead % bytesPerSample)

        // Convert 16-bit PCM to float
        for (i in 0 until safeBytes step 2) {
          val sample = (audioBuffer[i].toInt() and 0xFF) or ((audioBuffer[i + 1].toInt() and 0xFF) shl 8)
          floatBuffer[i / 2] = sample.toShort().toFloat() / Short.MAX_VALUE.toFloat()
        }

        val sampleCount = safeBytes / bytesPerSample
        val timestamp = System.currentTimeMillis()
        val sample =
          AudioCapture.AudioSample(
            samples = floatBuffer.copyOf(sampleCount),
            sampleRate = sampleRate,
            timestamp = timestamp,
          )

        audioSampleObserver?.invoke(sample)
        _audioSamples.emit(sample)
      }
    }
  }
}

private val koin = initKoin {}.koin

fun main() =
  application {
    Window(
      onCloseRequest = {
        exitApplication()
      },
      title = "ShakuHero - Desktop",
      icon = painterResource(Res.drawable.logo),
    ) {
      shakuHeroApp()
    }
  }
