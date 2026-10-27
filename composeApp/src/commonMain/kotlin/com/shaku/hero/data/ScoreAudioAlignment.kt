package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.serialization.Serializable
import kotlin.math.min

@Serializable
data class ScoreAudioAlignment(
  val scoreIndex: Int,
  val audioIndex: Int?,
  val confidence: Float,
  val manuallyCorrected: Boolean = false,
) {
  init {
    require(scoreIndex >= 0) { "Score event index cannot be negative" }
    require(audioIndex == null || audioIndex >= 0) { "Audio event index cannot be negative" }
    require(confidence in 0f..1f) { "Alignment confidence must be between zero and one" }
  }
}

object ScoreAudioAligner {
  private const val GAP_COST = 0.65

  fun align(
    scoreNotes: List<ShakuhachiNoteWithRegister>,
    audioNotes: List<ShakuhachiNoteWithRegister>,
  ): List<ScoreAudioAlignment> {
    if (scoreNotes.isEmpty()) return emptyList()
    if (audioNotes.isEmpty()) return scoreNotes.indices.map { index -> ScoreAudioAlignment(index, null, 0f) }

    val costs = Array(scoreNotes.size + 1) { DoubleArray(audioNotes.size + 1) }
    for (scoreIndex in 1..scoreNotes.size) costs[scoreIndex][0] = scoreIndex * GAP_COST
    for (audioIndex in 1..audioNotes.size) costs[0][audioIndex] = audioIndex * GAP_COST

    for (scoreIndex in 1..scoreNotes.size) {
      for (audioIndex in 1..audioNotes.size) {
        costs[scoreIndex][audioIndex] =
          min(
            min(
              costs[scoreIndex - 1][audioIndex - 1] + substitutionCost(scoreNotes[scoreIndex - 1], audioNotes[audioIndex - 1]),
              costs[scoreIndex - 1][audioIndex] + GAP_COST,
            ),
            costs[scoreIndex][audioIndex - 1] + GAP_COST,
          )
      }
    }

    val alignment = arrayOfNulls<ScoreAudioAlignment>(scoreNotes.size)
    var scoreIndex = scoreNotes.size
    var audioIndex = audioNotes.size
    while (scoreIndex > 0 || audioIndex > 0) {
      val diagonalCost =
        if (scoreIndex > 0 && audioIndex > 0) {
          costs[scoreIndex - 1][audioIndex - 1] + substitutionCost(scoreNotes[scoreIndex - 1], audioNotes[audioIndex - 1])
        } else {
          Double.POSITIVE_INFINITY
        }
      val deleteCost = if (scoreIndex > 0) costs[scoreIndex - 1][audioIndex] + GAP_COST else Double.POSITIVE_INFINITY
      val insertCost = if (audioIndex > 0) costs[scoreIndex][audioIndex - 1] + GAP_COST else Double.POSITIVE_INFINITY

      when {
        diagonalCost <= deleteCost && diagonalCost <= insertCost -> {
          val cost = substitutionCost(scoreNotes[scoreIndex - 1], audioNotes[audioIndex - 1])
          alignment[scoreIndex - 1] = ScoreAudioAlignment(scoreIndex - 1, audioIndex - 1, (1.0 - cost).toFloat())
          scoreIndex--
          audioIndex--
        }

        deleteCost <= insertCost -> {
          alignment[scoreIndex - 1] = ScoreAudioAlignment(scoreIndex - 1, null, 0f)
          scoreIndex--
        }

        else -> audioIndex--
      }
    }

    return alignment.mapIndexed { index, event -> event ?: ScoreAudioAlignment(index, null, 0f) }
  }

  private fun substitutionCost(
    scoreNote: ShakuhachiNoteWithRegister,
    audioNote: ShakuhachiNoteWithRegister,
  ): Double =
    when {
      scoreNote.note == audioNote.note && scoreNote.register == audioNote.register -> 0.0
      scoreNote.note == audioNote.note -> 0.35
      else -> 1.0
    }
}

fun applyScoreAudioDurations(
  scoreNotes: List<ShakuhachiNoteWithRegister>,
  audioNotes: List<ShakuhachiNoteWithRegister>,
  alignment: List<ScoreAudioAlignment>,
): List<ShakuhachiNoteWithRegister> {
  val alignmentByScoreIndex = alignment.associateBy { event -> event.scoreIndex }
  return scoreNotes.mapIndexed { index, note ->
    val match = alignmentByScoreIndex[index]
    val audioNote =
      match
        ?.takeIf { event -> event.confidence > 0f || event.manuallyCorrected }
        ?.audioIndex
        ?.let { audioIndex -> audioNotes.getOrNull(audioIndex) }
    if (audioNote == null) {
      note
    } else {
      note.copy(noteDuration = audioNote.noteDuration, measuredDurationMs = audioNote.measuredDurationMs)
    }
  }
}
