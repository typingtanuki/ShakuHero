package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonIgnoreUnknownKeys

/**
 * Data class representing a Shakuhachi song.
 *
 * @property id Unique identifier for the song.
 * @property title Display title of the song.
 * @property notes List of Shakuhachi notes with their durations and expression.
 * @property difficulty Song difficulty on a 1-5 scale.
 * @property timeSignature The time signature defining the musical meter (default: 4/4).
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonIgnoreUnknownKeys
data class ShakuhachiSong(
  val id: String,
  val title: String,
  val notes: List<ShakuhachiNoteWithRegister>,
  val difficulty: Int = 1,
  val timeSignature: TimeSignature = TimeSignature.COMMON_TIME,
  val practiceTip: String? = null,
  val recommendedLength: ShakuhachiLength? = null,
  val tempoChanges: List<SongTempoChange> = emptyList(),
  val timeSignatureChanges: List<SongTimeSignatureChange> = emptyList(),
  val initialTempoBpm: Float? = null,
) {
  fun noteStartInSixteenths(index: Int): Double = notes.take(index).sumOf { it.noteDuration.toDouble() }

  fun durationMsAt(
    startInSixteenths: Double,
    durationInSixteenths: Double,
    fallbackBpm: Float,
    measuredDurationMs: Long? = null,
  ): Long {
    if (measuredDurationMs != null && tempoChanges.isEmpty()) {
      val sourceBpm = initialTempoBpm ?: fallbackBpm
      return (measuredDurationMs * sourceBpm.toDouble() / fallbackBpm.toDouble()).toLong()
    }
    val end = startInSixteenths + durationInSixteenths
    var position = startInSixteenths
    var elapsedMs = 0.0
    while (position < end) {
      val bpm =
        tempoChanges.lastOrNull { it.positionInSixteenths <= position }?.beatsPerMinute
          ?: initialTempoBpm ?: fallbackBpm
      val nextChange = tempoChanges.firstOrNull { it.positionInSixteenths > position }?.positionInSixteenths ?: end
      val segmentEnd = minOf(end, nextChange)
      elapsedMs += (segmentEnd - position) * 15_000.0 / bpm
      position = segmentEnd
    }
    return elapsedMs.toLong()
  }

  fun timeSignatureAt(positionInSixteenths: Double): TimeSignature =
    timeSignatureChanges.lastOrNull { it.positionInSixteenths <= positionInSixteenths }?.timeSignature ?: timeSignature
}
