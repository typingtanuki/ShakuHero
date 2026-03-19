package com.shaku.hero.data

import kotlinx.serialization.Serializable

/**
 * Represents a musical time signature that defines how many beats are in each measure.
 *
 * Time signatures consist of a numerator (beats per measure) and denominator (note value that gets one beat).
 * For example, 4/4 means 4 quarter-note beats per measure, while 6/8 means 6 eighth-note beats per measure.
 *
 * @property numerator The number of beats in each measure (must be positive).
 * @property denominator The note value that receives one beat (must be positive, e.g., 4 = quarter note, 8 = eighth note).
 * @property sixteenthNotesPerMeasure The total duration of a measure in sixteenth notes. Calculated as numerator * (16 / denominator).
 *
 * @see COMMON_TIME Standard 4/4 time signature.
 * @see WALTZ_TIME Waltz time with 3 quarter-note beats per measure.
 * @see SIX_EIGHT Compound duple time with 6 eighth-note beats per measure.
 */
@Serializable
data class TimeSignature(
  val numerator: Int,
  val denominator: Int,
  val sixteenthNotesPerMeasure: Int = numerator * (16 / denominator),
) {
  init {
    require(numerator > 0) { "Time signature numerator must be positive" }
    require(denominator > 0) { "Time signature denominator must be positive" }
    require(sixteenthNotesPerMeasure > 0) { "Time signature must have at least one sixteenth note per measure" }
  }

  /**
   * Formats the time signature as a human-readable string (e.g., "4/4", "3/4", "6/8").
   */
  fun format(): String = "$numerator/$denominator"

  companion object {
    /** Standard common time: 4 quarter-note beats per measure. */
    val COMMON_TIME = TimeSignature(4, 4)

    /** Waltz time: 3 quarter-note beats per measure. */
    val WALTZ_TIME = TimeSignature(3, 4)

    /** Cut time: 2 half-note beats per measure (also called 2/2). */
    val CUT_TIME = TimeSignature(2, 2)

    /** Compound duple time: 6 eighth-note beats per measure. */
    val SIX_EIGHT = TimeSignature(6, 8)

    /**
     * Creates a TimeSignature from MIDI time signature meta event bytes.
     *
     * @param nn The numerator (bytes[0]).
     * @param dd The denominator power (bytes[1], where 2^n = denominator).
     * @param mm MIDI clocks per metronome click (unused for display).
     * @return A new TimeSignature instance.
     */
    fun fromMidiBytes(
      nn: Int,
      dd: Int,
      mm: Int = 8,
    ): TimeSignature {
      val denominator = 1 shl dd
      val sixteenthNotesPerMeasure = nn * (16 / denominator)
      return TimeSignature(nn, denominator, sixteenthNotesPerMeasure)
    }
  }
}
