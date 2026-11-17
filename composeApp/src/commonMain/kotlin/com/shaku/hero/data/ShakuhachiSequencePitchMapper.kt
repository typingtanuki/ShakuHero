package com.shaku.hero.data

import kotlin.math.abs
import kotlin.math.roundToInt

internal data class ShakuhachiPitchSequenceCandidate(
  val note: ShakuhachiNote,
  val register: ShakuhachiRegister,
  val midiPosition: Double,
)

internal object ShakuhachiSequencePitchMapper {
  fun mapSequence(
    observedMidiPositions: List<Double>,
    candidatesByEvent: List<List<ShakuhachiPitchSequenceCandidate>>,
  ): List<ShakuhachiPitchSequenceCandidate>? {
    require(observedMidiPositions.size == candidatesByEvent.size)
    if (observedMidiPositions.isEmpty()) return emptyList()

    val costRows = ArrayList<IntArray>(observedMidiPositions.size)
    val backPointers = ArrayList<IntArray>(observedMidiPositions.size)
    for (eventIndex in observedMidiPositions.indices) {
      val candidates = candidatesByEvent[eventIndex]
      if (candidates.isEmpty()) return null
      val costs = IntArray(candidates.size) { Int.MAX_VALUE }
      val previousIndices = IntArray(candidates.size) { -1 }
      if (eventIndex == 0) {
        candidates.forEachIndexed { candidateIndex, candidate ->
          costs[candidateIndex] =
            pitchFitCost(observedMidiPositions[eventIndex], candidate.midiPosition) + fingeringCost(candidate.note, candidate.register)
        }
      } else {
        val previousCandidates = candidatesByEvent[eventIndex - 1]
        val previousCosts = costRows[eventIndex - 1]
        candidates.forEachIndexed { candidateIndex, candidate ->
          previousCandidates.forEachIndexed { previousIndex, previousCandidate ->
            val previousCost = previousCosts[previousIndex]
            if (previousCost != Int.MAX_VALUE) {
              val cost =
                previousCost +
                  transitionCost(
                    previousCandidate.note,
                    previousCandidate.register,
                    candidate.note,
                    candidate.register,
                  ) +
                  fingeringCost(candidate.note, candidate.register) +
                  pitchFitCost(observedMidiPositions[eventIndex], candidate.midiPosition)
              if (cost < costs[candidateIndex]) {
                costs[candidateIndex] = cost
                previousIndices[candidateIndex] = previousIndex
              }
            }
          }
        }
        if (costs.all { cost -> cost == Int.MAX_VALUE }) return null
      }
      costRows.add(costs)
      backPointers.add(previousIndices)
    }

    val finalCosts = costRows.last()
    var selectedIndex = 0
    for (candidateIndex in 1 until finalCosts.size) {
      if (finalCosts[candidateIndex] < finalCosts[selectedIndex]) selectedIndex = candidateIndex
    }
    val selectedIndices = IntArray(observedMidiPositions.size)
    selectedIndices[selectedIndices.lastIndex] = selectedIndex
    for (eventIndex in selectedIndices.lastIndex downTo 1) {
      selectedIndices[eventIndex - 1] = backPointers[eventIndex][selectedIndices[eventIndex]]
    }
    return candidatesByEvent.indices.map { eventIndex -> candidatesByEvent[eventIndex][selectedIndices[eventIndex]] }
  }

  fun pitchFitCost(
    observedMidiPosition: Double,
    candidateMidiPosition: Double,
  ): Int = (abs(observedMidiPosition - candidateMidiPosition) * 100.0).roundToInt()

  fun fingeringCost(
    note: ShakuhachiNote,
    register: ShakuhachiRegister,
  ): Int {
    if (note == ShakuhachiNote.REST) return 0
    val registerCost =
      when (register) {
        ShakuhachiRegister.OTSU -> 0
        ShakuhachiRegister.KAN -> 6
        ShakuhachiRegister.DAI_KAN -> 40
      }
    val meriCost =
      when {
        note.isDaiMeri() -> 12
        note.isMeri() -> 4
        else -> 0
      }
    return registerCost + meriCost
  }

  fun transitionCost(
    previousNote: ShakuhachiNote,
    previousRegister: ShakuhachiRegister,
    nextNote: ShakuhachiNote,
    nextRegister: ShakuhachiRegister,
  ): Int {
    if (previousNote == ShakuhachiNote.REST || nextNote == ShakuhachiNote.REST) return 0
    var holeChanges = 0
    var partialUsePenalty = 0
    previousNote.holeStates.indices.forEach { index ->
      val previousHole = previousNote.holeStates[index]
      val nextHole = nextNote.holeStates[index]
      if (previousHole != nextHole) holeChanges++
      if (previousHole == HoleState.PARTIALLY_CLOSED || nextHole == HoleState.PARTIALLY_CLOSED) partialUsePenalty++
    }
    val registerShift = if (previousRegister != nextRegister) 6 else 0
    return (holeChanges * 2) + partialUsePenalty + registerShift
  }
}
