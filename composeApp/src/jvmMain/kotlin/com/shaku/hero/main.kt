package com.shaku.hero

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.shaku.hero.audio.AudioCapture
import com.shaku.hero.audio.createAudioCapture
import com.shaku.hero.ui.ShakuHeroApp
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
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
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

    private val _captureState = MutableStateFlow<AudioCapture.CaptureState>(AudioCapture.CaptureState.IDLE)
    override val captureState: StateFlow<AudioCapture.CaptureState> = _captureState.asStateFlow()

    private var audioLine: TargetDataLine? = null
    private var captureJob: Job? = null
    private var captureScope: CoroutineScope? = null
    private var bufferSize: Int = 1024
    private var sampleRate: Int = 44100

    override suspend fun startCapture(
        sampleRate: Int,
        bufferSize: Int,
    ): Boolean {
        return withContext(Dispatchers.IO) {
            if (_captureState.value != AudioCapture.CaptureState.IDLE) {
                return@withContext false
            }

            this@DesktopAudioCapture.sampleRate = sampleRate
            this@DesktopAudioCapture.bufferSize = bufferSize

            _captureState.value = AudioCapture.CaptureState.STARTING

            try {
                // Set up audio format
                val format =
                    AudioFormat(
                        sampleRate.toFloat(),
                        16, // sample size in bits
                        1, // channels (mono)
                        true, // signed
                        false, // bigEndian
                    )

                // Get audio input
                val dataLineInfo = DataLine.Info(TargetDataLine::class.java, format)

                if (!AudioSystem.isLineSupported(dataLineInfo)) {
                    _captureState.value = AudioCapture.CaptureState.ERROR
                    return@withContext false
                }

                audioLine = AudioSystem.getLine(dataLineInfo) as TargetDataLine
                audioLine?.open(format, bufferSize)
                audioLine?.start()

                _captureState.value = AudioCapture.CaptureState.CAPTURING

                // Start capture coroutine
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

    override suspend fun stopCapture() {
        withContext(Dispatchers.IO) {
            if (_captureState.value == AudioCapture.CaptureState.IDLE) {
                return@withContext
            }

            _captureState.value = AudioCapture.CaptureState.STOPPING

            captureJob?.cancel()
            captureJob = null

            audioLine?.apply {
                stop()
                close()
            }
            audioLine = null

            captureScope = null

            _captureState.value = AudioCapture.CaptureState.IDLE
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
        val audioBuffer = ByteArray(bufferSize)
        val floatBuffer = FloatArray(bufferSize / 2) // 16-bit samples -> 2 bytes per sample

        var frameCount = 0

        while (_captureState.value == AudioCapture.CaptureState.CAPTURING) {
            val bytesRead = audioLine?.read(audioBuffer, 0, bufferSize) ?: 0

            if (bytesRead > 0) {
                // Debug: Check actual format of the line
                val actualFormat = audioLine?.format

                // Convert 16-bit PCM to float
                for (i in 0 until bytesRead step 2) {
                    val sample = (audioBuffer[i].toInt() and 0xFF) or ((audioBuffer[i + 1].toInt() and 0xFF) shl 8)
                    floatBuffer[i / 2] = sample.toShort().toFloat() / Short.MAX_VALUE.toFloat()
                }

                val timestamp = System.currentTimeMillis()
                val sample =
                    AudioCapture.AudioSample(
                        samples = floatBuffer.copyOf(bytesRead / 2),
                        sampleRate = sampleRate,
                        timestamp = timestamp,
                    )

                _audioSamples.emit(sample)
                frameCount++
            }
        }
    }
}

fun main() =
    application {
        Window(
            onCloseRequest = {
                exitApplication()
            },
            title = "ShakuHero - Desktop",
        ) {
            val audioCapture = createAudioCapture()
            ShakuHeroApp(audioCapture)
        }
    }
