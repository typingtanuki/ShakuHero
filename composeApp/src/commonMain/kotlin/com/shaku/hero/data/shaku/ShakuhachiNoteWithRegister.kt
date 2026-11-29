package com.shaku.hero.data.shaku

import com.shaku.hero.data.NoteExpressionPoint
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import kotlinx.serialization.Serializable

/**
 * Data class representing a Shakuhachi note with its register and expression.
 * [measuredDurationMs] retains audio timing when the sixteenth-note duration is only an approximation.
 */
@Serializable
data class ShakuhachiNoteWithRegister(
  val note: ShakuhachiNote,
  val register: ShakuhachiRegister,
  val noteDuration: Int,
  val vibrato: Float = 0f,
  val tremoloAmplitude: Float = 0f,
  val attackStrength: Float = 1.0f,
  val releaseStrength: Float = 0.5f,
  val decay: Float = 0f,
  val pitchBend: Float = 0f,
  val expression: Float = 1.0f,
  val brightness: Float = 0.5f,
  val aftertouch: Float = 0f,
  val portamento: Boolean = false,
  val muraIki: Boolean = false,
  val breathPause: Boolean = false,
  val shading: Boolean = false,
  val karakara: Boolean = false,
  val korokoro: Boolean = false,
  val myoanDoubleBarEnd: Boolean = false,
  val tamane: Boolean = false,
  val koro: Boolean = false,
  val kari: Boolean = false,
  val nayashi: Boolean = false,
  val yuri: Boolean = false,
  val dynamicSwell: Boolean = false,
  val oshimeri: Boolean = false,
  val repeatArticulation: Boolean = false,
  val expressionCurve: List<NoteExpressionPoint> = emptyList(),
  /** Note's starting amplitude, normalized to the loudest available amplitude. */
  val volume: Float = 1f,
  /** Number of `v` markers, each lowering amplitude by 25 percentage points. */
  val volumeFadeCount: Int = 0,
  /** Number of `^` markers, each raising amplitude by 25 percentage points. */
  val volumeCrescendoCount: Int = 0,
  val measuredDurationMs: Long? = null,
  /** Mean pitch-detector support for imported audio; this is a review hint, not a probability. */
  val transcriptionConfidence: Float? = null,
  /** Explicit final volume for linear ramps that cannot use duration-limited notation markers. */
  val endVolume: Float? = null,
) {
  init {
    require(volume.isFinite() && volume in 0f..1f) { "Volume must be between 0 and 1" }
    require(volumeFadeCount in 0..4) { "Volume fade count must be between 0 and 4" }
    require(volumeCrescendoCount in 0..4) { "Volume crescendo count must be between 0 and 4" }
    require(volumeFadeCount == 0 || volumeCrescendoCount == 0) { "A note cannot mix v and ^ volume markers" }
    require(endVolume == null || (endVolume.isFinite() && endVolume in 0f..1f)) { "End volume must be between 0 and 1" }
    require(
      endVolume == null ||
        (
          volumeFadeCount == 0 &&
            volumeCrescendoCount == 0 &&
            note != ShakuhachiNote.REST &&
            note != ShakuhachiNote.PHRASE_END
        ),
    ) { "Explicit volume ramps require a pitched note and cannot mix with notation markers" }
    require(
      transcriptionConfidence == null ||
        (transcriptionConfidence.isFinite() && transcriptionConfidence in 0f..1f),
    ) { "Transcription confidence must be between 0 and 1" }
    require(
      (volumeFadeCount == 0 && volumeCrescendoCount == 0) ||
        (note != ShakuhachiNote.REST && note != ShakuhachiNote.PHRASE_END && noteDuration >= 4),
    ) { "Volume changes require a full note (four sixteenths) or longer" }
  }

  fun hasVolumeRamp(): Boolean = endVolume != null || volumeFadeCount > 0 || volumeCrescendoCount > 0

  fun volumeAtProgress(progress: Double): Float {
    require(progress.isFinite()) { "Volume progress must be finite" }
    val targetVolume =
      endVolume
        ?: when {
          volumeFadeCount > 0 -> volume * (1f - volumeFadeCount * 0.25f)
          volumeCrescendoCount > 0 -> volume + volumeCrescendoCount * 0.25f
          else -> volume
        }
    val normalizedProgress = progress.coerceIn(0.0, 1.0).toFloat()
    return (volume + (targetVolume - volume) * normalizedProgress).coerceIn(0f, 1f)
  }

  fun volumeSegment(
    startProgress: Double,
    endProgress: Double,
  ): ShakuhachiNoteWithRegister {
    if (!hasVolumeRamp()) return this
    require(startProgress.isFinite() && startProgress in 0.0..1.0)
    require(endProgress.isFinite() && endProgress in 0.0..1.0 && endProgress > startProgress)

    val segmentStartVolume = volumeAtProgress(startProgress)
    val segmentEndVolume = volumeAtProgress(endProgress)
    return copy(
      volume = segmentStartVolume,
      volumeFadeCount = 0,
      volumeCrescendoCount = 0,
      endVolume = segmentEndVolume,
    )
  }

  fun expressionAt(positionInSixteenths: Double): Float {
    var previousPosition = 0.0
    var previousExpression = expression
    for (point in expressionCurve) {
      val nextExpression = point.expression ?: previousExpression
      if (positionInSixteenths <= point.positionInSixteenths) {
        val segmentLength = point.positionInSixteenths - previousPosition
        val progress =
          if (segmentLength > 0.0) {
            ((positionInSixteenths - previousPosition) / segmentLength).toFloat().coerceIn(0f, 1f)
          } else {
            1f
          }
        return previousExpression + (nextExpression - previousExpression) * progress
      }
      previousPosition = point.positionInSixteenths
      previousExpression = nextExpression
    }
    return previousExpression
  }

  fun hasExpressionChanges(): Boolean = expressionCurve.any { it.expression != null && it.expression != expression }

  fun hasRepeatArticulationAfter(previous: ShakuhachiNoteWithRegister?): Boolean =
    repeatArticulation ||
      (
        note != ShakuhachiNote.REST &&
          note != ShakuhachiNote.PHRASE_END &&
          previous?.note == note &&
          previous.register == register
      )
}

internal fun restoreMeasuredDurationsIfUnchanged(
  source: List<ShakuhachiNoteWithRegister>,
  edited: List<ShakuhachiNoteWithRegister>,
): List<ShakuhachiNoteWithRegister> =
  if (source.map { it.copy(measuredDurationMs = null) } == edited) {
    edited.mapIndexed { index, note -> note.copy(measuredDurationMs = source[index].measuredDurationMs) }
  } else {
    edited
  }
