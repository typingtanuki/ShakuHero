package com.shaku.hero.audio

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
   * @param atariFrequency Optional frequency to use for 'atari' (strike) effects
   * @param attackStrength Attack strength (0.1 to 2.0)
   * @param releaseStrength Release strength (0.01 to 2.0)
   * @param vibrato Vibrato depth (0 to 1)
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
    atariFrequency: Float? = null,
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
    atariOnAttack: Boolean = false,
    endVolume: Float = volume,
  )

  /**
   * Stop any currently playing tone.
   */
  fun stopTone()

  /** Releases any persistent platform playback resources. */
  fun release() {}

  /**
   * Prepare the tone player for playback. This can be used to warm up audio resources
   * to reduce lag when the first note is played.
   */
  fun prepare() {}

  /**
   * Returns the current estimated audio output latency in milliseconds.
   */
  fun getLatencyMs(): Long = 0
}
