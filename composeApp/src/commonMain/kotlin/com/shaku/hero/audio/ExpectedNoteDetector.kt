package com.shaku.hero.audio

/**
 * Interface for detecting whether the expected note is being played.
 */
interface ExpectedNoteDetector {
  /**
   * Result of expected-note detection.
   * @param isExpected True if the expected note is detected within the current precision setting.
   * @param confidence Confidence in the detection (0.0 to 1.0).
   * @param detectedFrequency Detected dominant frequency in Hz, null if no reliable signal.
   * @param proximity Proximity to the expected note (0.0 to 1.0).
   * @param timestamp Monotonic milliseconds elapsed since this detector was created at call processing time, not sample capture or wall-clock time. Reused decisions receive the current call's timestamp.
   */
  data class DetectionResult(
    val isExpected: Boolean,
    val confidence: Float,
    val detectedFrequency: Float?,
    val proximity: Float,
    val timestamp: Long,
  )

  /**
   * Detect if the expected note is present in the provided audio samples.
   * @param samples Audio samples.
   * @param sampleRate Sample rate in Hz.
   * @param expectedFrequency Expected note frequency in Hz.
   * @param precision Precision setting (0.0 to 1.0). Higher values mean tighter tolerance.
   */
  fun detectExpectedNote(
    samples: FloatArray,
    sampleRate: Int,
    expectedFrequency: Float,
    precision: Float,
    expectedFrequencyRange: ClosedFloatingPointRange<Float>? = null,
  ): DetectionResult

  /**
   * Reset any internal state.
   */
  fun reset()
}
