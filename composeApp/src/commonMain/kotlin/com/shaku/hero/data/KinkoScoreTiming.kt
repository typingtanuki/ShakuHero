package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** Explicit timing for one note in the guide's pulse grid; one pulse is four sixteenth units. */
@Serializable
data class KinkoNoteTiming(
  val onsetInSixteenths: Int,
  val durationInSixteenths: Int,
) {
  init {
    require(onsetInSixteenths >= 0) { "Kinko note onset cannot be negative" }
    require(durationInSixteenths >= 0) { "Kinko note duration cannot be negative" }
  }
}

@Serializable
data class KinkoBeatPoint(
  val positionInSixteenths: Int,
  val side: KinkoBeatSide,
  val silent: Boolean = false,
) {
  init {
    require(positionInSixteenths >= 0) { "Kinko beat point cannot be negative" }
  }
}

@Serializable
enum class KinkoBeatSide {
  DOWNBEAT,
  UPBEAT,
}

@Serializable
data class KinkoScoreTiming(
  val noteTimings: List<KinkoNoteTiming>,
  val beatPoints: List<KinkoBeatPoint>,
) {
  init {
    require(
      noteTimings.all { it.onsetInSixteenths.toLong() + it.durationInSixteenths <= Int.MAX_VALUE } &&
        (1 until noteTimings.size).all { index ->
          noteTimings[index].onsetInSixteenths.toLong() >=
            noteTimings[index - 1].onsetInSixteenths.toLong() + noteTimings[index - 1].durationInSixteenths
        },
    ) {
      "Kinko notes must be ordered and cannot overlap"
    }
    require(
      (1 until beatPoints.size).all { index ->
        beatPoints[index - 1].positionInSixteenths < beatPoints[index].positionInSixteenths
      },
    ) {
      "Kinko beat points must be in strictly increasing order"
    }
    val end = noteTimings.maxOfOrNull { it.onsetInSixteenths.toLong() + it.durationInSixteenths } ?: 0L
    require(beatPoints.all { it.positionInSixteenths <= end }) { "Kinko beat point exceeds the score duration" }
  }

  fun beatPointsForNote(index: Int): List<KinkoBeatPoint> {
    val timing = noteTimings[index]
    val end = timing.onsetInSixteenths + timing.durationInSixteenths
    return beatPoints
      .filter { it.positionInSixteenths >= timing.onsetInSixteenths && it.positionInSixteenths < end }
      .map { it.copy(positionInSixteenths = it.positionInSixteenths - timing.onsetInSixteenths) }
  }

  companion object {
    fun fromMidiEvents(
      notes: List<ShakuhachiNoteWithRegister>,
      noteTimings: List<KinkoNoteTiming>,
      initialTimeSignature: TimeSignature,
      timeSignatureChanges: List<SongTimeSignatureChange>,
    ): KinkoScoreTiming {
      require(notes.size == noteTimings.size) { "MIDI note timing must match converted notes" }
      val end = noteTimings.maxOfOrNull { it.onsetInSixteenths + it.durationInSixteenths } ?: 0
      val meterChanges = mutableMapOf(0.0 to SongTimeSignatureChange(0.0, initialTimeSignature))
      timeSignatureChanges.forEach { change -> meterChanges[change.positionInSixteenths] = change }
      val meters = meterChanges.values.sortedBy { it.positionInSixteenths }
      val points = mutableMapOf<Int, KinkoBeatSide>()
      meters.forEachIndexed { index, meter ->
        val start = meter.positionInSixteenths.roundToInt().coerceAtLeast(0)
        val segmentEnd =
          meters
            .getOrNull(index + 1)
            ?.positionInSixteenths
            ?.roundToInt()
            ?.coerceAtMost(end) ?: end
        val beatLength = 16.0 / meter.timeSignature.denominator
        val halfBeat = (beatLength / 2.0).roundToInt().coerceAtLeast(1)
        val fullBeat = beatLength.roundToInt().coerceAtLeast(1)
        var position = start
        while (position <= segmentEnd && position <= end) {
          points[position] = KinkoBeatSide.DOWNBEAT
          val upbeat = position + halfBeat
          if (upbeat <= segmentEnd && upbeat <= end) points[upbeat] = KinkoBeatSide.UPBEAT
          position += fullBeat
        }
      }
      val beatPoints =
        points.toSortedMap().map { entry ->
          val position = entry.key
          val hasNoteAttack =
            notes.indices.any { index ->
              notes[index].note != ShakuhachiNote.REST && noteTimings[index].onsetInSixteenths == position
            }
          KinkoBeatPoint(position, entry.value, silent = !hasNoteAttack)
        }
      return KinkoScoreTiming(noteTimings, beatPoints)
    }
  }
}
