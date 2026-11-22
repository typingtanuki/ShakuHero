package com.shaku.hero.audio

/**
 * Interface for pitch detection from audio samples
 */
interface PitchDetector {
  /**
   * Result of pitch detection
   * @param pitch Detected pitch in Hz, null if no pitch detected
   * @param confidence Confidence in the detection (0.0 to 1.0)
   * @param timestamp Monotonic milliseconds elapsed since this detector was created, at call processing time. This is not sample capture or wall-clock time.
   */
  data class PitchResult(
    val pitch: Float?,
    val confidence: Float,
    val timestamp: Long,
    val analysisTimeMs: Long? = null,
    /** Offline grouping evidence for continuous modulation, not a new same-pitch attack. */
    val continuesModulatedSustain: Boolean = false,
  )

  /**
   * Detect pitch from audio samples
   * @param samples Audio samples
   * @param sampleRate Sample rate in Hz
   * @return Pitch detection result
   */
  fun detectPitch(
    samples: FloatArray,
    sampleRate: Int,
  ): PitchResult

  fun detectPitch(
    samples: FloatArray,
    sampleRate: Int,
    minFrequencyHz: Float,
    maxFrequencyHz: Float,
  ): PitchResult = detectPitch(samples, sampleRate)

  /**
   * Reset any internal state
   */
  fun reset()
}
