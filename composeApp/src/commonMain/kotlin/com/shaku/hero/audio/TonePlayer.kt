package com.shaku.hero.audio

import com.shaku.hero.data.PerformanceTake

internal fun mixTakeAndGuide(
  guideSample: Float,
  takeSample: Float,
  takeMix: Float,
): Float {
  val mix = takeMix.coerceIn(0f, 1f)
  return (guideSample * (1f - mix) + takeSample * mix).coerceIn(-1f, 1f)
}

/**
 * Interface for playing a tone of a given frequency and duration.
 * Platform-specific implementations should provide actual sound playback.
 */
interface TonePlayer {
  /**
   * Play a tone at the given frequency (Hz) for the specified duration (milliseconds).
   * This should be non-blocking if possible.
   *
   * @param frequency Frequency in Hz
   * @param durationMs Duration in milliseconds
   * @param volume Volume (0.0 to 1.0)
   * @param attackStrength Attack strength (0.1 to 2.0)
   * @param releaseStrength Release strength (0.01 to 2.0)
   * @param vibrato Normalized vibrato depth (0 to 1), capped at 20 cents from the target pitch
   * @param tremoloAmplitude Tremolo amplitude (0 to 1)
   * @param pitchBend Pitch bend in semitones
   * @param decay Decay rate (0 to 1)
   * @param expression Expression level (0 to 1)
   * @param brightness Brightness level (0 to 1)
   * @param aftertouch Aftertouch level (0 to 1)
   * @param portamento Whether portamento is enabled
   */
  fun playTone(
    frequency: Float,
    durationMs: Long,
    volume: Float,
    attackStrength: Float = 1.0f,
    releaseStrength: Float = 0.5f,
    vibrato: Float = 0f,
    tremoloAmplitude: Float = 0f,
    pitchBend: Float = 0f,
    decay: Float = 0f,
    expression: Float = 1.0f,
    brightness: Float = 0.5f,
    aftertouch: Float = 0f,
    portamento: Boolean = false,
    repeatArticulation: Boolean = false,
    endVolume: Float = volume,
  )

  /**
   * Stop any currently playing tone.
   */
  fun stopTone()

  fun startTakePlayback(
    take: PerformanceTake,
    takeMix: Float,
  ) {}

  fun setTakeMix(takeMix: Float) {}

  fun pauseTakePlayback() {}

  fun resumeTakePlayback() {}

  fun stopTakePlayback() {}

  /** Releases any persistent platform playback resources. */
  fun release() {}

  /**
   * Prepare the tone player for playback and report whether its audio output is usable.
   */
  suspend fun prepare(): Result<Unit> = Result.success(Unit)

  /**
   * Returns the current estimated audio output latency in milliseconds.
   */
  fun getLatencyMs(): Long = 0
}

internal const val TONE_OUTPUT_FAILURE_TITLE = "Audio Output Unavailable"

internal fun toneOutputFailureMessage(failure: Throwable): String {
  val details = failure.message?.takeIf { message -> message.isNotBlank() }
  return if (details == null) {
    "No usable audio output is available. Connect or select a speaker or headphones, then retry playback."
  } else {
    "No usable audio output is available. Connect or select a speaker or headphones, then retry playback. Details: $details"
  }
}
