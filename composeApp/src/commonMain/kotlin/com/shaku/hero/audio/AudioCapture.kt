package com.shaku.hero.audio

import kotlinx.coroutines.flow.Flow

internal inline fun handleAudioReadFailure(
  result: Int,
  onFailure: () -> Unit,
): Boolean {
  if (result >= 0) return false
  onFailure()
  return true
}

/**
 * Interface for audio capture functionality across platforms
 */
interface AudioCapture {
  /**
   * Audio sample data
   * @param samples Array of audio samples
   * @param sampleRate Sample rate in Hz
   * @param timestamp Timestamp of when the sample was captured
   */
  data class AudioSample(
    val samples: FloatArray,
    val sampleRate: Int,
    val timestamp: Long,
  ) {
    override fun equals(other: Any?): Boolean {
      if (this === other) return true
      if (javaClass != other?.javaClass) return false

      other as AudioSample

      if (sampleRate != other.sampleRate) return false
      if (timestamp != other.timestamp) return false
      if (!samples.contentEquals(other.samples)) return false

      return true
    }

    override fun hashCode(): Int {
      var result = sampleRate
      result = 31 * result + timestamp.hashCode()
      result = 31 * result + samples.contentHashCode()
      return result
    }
  }

  /**
   * Current state of audio capture
   */
  enum class CaptureState {
    IDLE, // Not capturing
    STARTING, // Starting capture
    CAPTURING, // Actively capturing audio
    STOPPING, // Stopping capture
    ERROR, // Error occurred
  }

  /**
   * Flow that emits audio samples when capturing
   */
  val audioSamples: Flow<AudioSample>

  /**
   * Flow that emits capture state changes
   */
  val captureState: Flow<CaptureState>

  /** Registers one low-overhead observer on the existing capture stream. */
  fun setAudioSampleObserver(observer: ((AudioSample) -> Unit)?) {}

  /**
   * Start audio capture
   * @param sampleRate Desired sample rate in Hz
   * @param bufferSize Desired buffer size in samples
   * @return true if capture was started successfully, false otherwise
   */
  suspend fun startCapture(
    sampleRate: Int = 44100,
    bufferSize: Int = 1024,
  ): Boolean

  /**
   * Stop audio capture
   */
  suspend fun stopCapture()

  /**
   * Check if microphone permission is granted
   * @return true if permission is granted, false otherwise
   */
  suspend fun hasMicrophonePermission(): Boolean

  /**
   * Request microphone permission
   * @return true if permission was granted, false otherwise
   */
  suspend fun requestMicrophonePermission(): Boolean

  /**
   * Release all resources
   */
  fun release()
}
