package com.shaku.hero.data

import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class ShakuhachiPitchSequenceCandidate(
  val note: ShakuhachiNote,
  val register: ShakuhachiRegister,
  val midiPosition: Double,
)

internal data class PlayableShakuhachiNotation(
  val notes: List<ShakuhachiNoteWithRegister>,
  val transpositionSemitones: Int,
)

internal data class ShakuhachiStartingPitchAnchor(
  val eventIndex: Int,
  val midiPosition: Double,
)

internal object ShakuhachiSequencePitchMapper {
  private const val MAX_STARTING_PITCH_ANCHOR_PENALTY = 10

  private val playableCandidatesByInterval =
    ShakuhachiNote.allNotes
      .filter { note -> note != ShakuhachiNote.REST && note != ShakuhachiNote.PHRASE_END }
      .flatMap { note ->
        ShakuhachiRegister.allRegisters.map { register ->
          ShakuhachiPitchSequenceCandidate(note, register, (note.intervalFromRo + register.registerShift).toDouble())
        }
      }.groupBy { candidate -> candidate.midiPosition.toInt() }

  fun simplifyNotation(
    notes: List<ShakuhachiNoteWithRegister>,
    startingPitchAnchor: ShakuhachiStartingPitchAnchor? = null,
  ): PlayableShakuhachiNotation {
    val eventIndices =
      notes.indices.filter { index ->
        notes[index].note != ShakuhachiNote.REST && notes[index].note != ShakuhachiNote.PHRASE_END
      }
    if (eventIndices.isEmpty()) return PlayableShakuhachiNotation(notes, 0)
    val sourceIntervals = eventIndices.map { index -> notes[index].note.intervalFromRo + notes[index].register.registerShift }
    val transitionBreaks = BooleanArray(eventIndices.size) { index -> index > 0 && eventIndices[index] != eventIndices[index - 1] + 1 }
    val anchoredSourceNote = startingPitchAnchor?.eventIndex?.let { eventIndex -> notes.getOrNull(eventIndex) }
    val startingAnchorSequenceIndex = startingPitchAnchor?.let { anchor -> eventIndices.indexOf(anchor.eventIndex) } ?: -1
    var bestCost = Int.MAX_VALUE
    var bestShift = 0
    var bestSequence: List<ShakuhachiPitchSequenceCandidate>? = null
    val allowedTranspositions =
      if (startingPitchAnchor == null) {
        -6..6
      } else {
        -1..1
      }
    for (shift in allowedTranspositions) {
      val shiftedIntervals = sourceIntervals.map { interval -> (interval + shift).toDouble() }
      val candidates = shiftedIntervals.map { interval -> playableCandidatesByInterval[interval.toInt()].orEmpty() }
      val sequence = mapSequence(shiftedIntervals, candidates, transitionBreaks) ?: continue
      if (startingAnchorSequenceIndex >= 0 && anchoredSourceNote != null) {
        val mappedAnchor = sequence[startingAnchorSequenceIndex]
        if (fingeringCost(mappedAnchor.note, mappedAnchor.register) > fingeringCost(anchoredSourceNote.note, anchoredSourceNote.register)) {
          continue
        }
      }
      var cost = 0
      sequence.forEachIndexed { index, candidate ->
        cost += fingeringCost(candidate.note, candidate.register)
        if (index == startingAnchorSequenceIndex) {
          val anchorPosition = startingPitchAnchor?.midiPosition ?: candidate.midiPosition
          cost += pitchFitCost(anchorPosition, candidate.midiPosition).coerceAtMost(MAX_STARTING_PITCH_ANCHOR_PENALTY)
        }
        if (index > 0 && !transitionBreaks[index]) {
          val previous = sequence[index - 1]
          cost += transitionCost(previous.note, previous.register, candidate.note, candidate.register)
        }
      }
      if (cost < bestCost || (cost == bestCost && abs(shift) < abs(bestShift))) {
        bestCost = cost
        bestShift = shift
        bestSequence = sequence
      }
    }
    val selected = bestSequence ?: return PlayableShakuhachiNotation(notes, 0)
    var simplifiedNotes: MutableList<ShakuhachiNoteWithRegister>? = null
    eventIndices.forEachIndexed { index, eventIndex ->
      val candidate = selected[index]
      val note = notes[eventIndex]
      if (note.note != candidate.note || note.register != candidate.register) {
        val result = simplifiedNotes ?: notes.toMutableList().also { simplifiedNotes = it }
        result[eventIndex] = note.copy(note = candidate.note, register = candidate.register)
      }
    }
    return PlayableShakuhachiNotation(simplifiedNotes ?: notes, bestShift)
  }

  fun mapSequence(
    observedMidiPositions: List<Double>,
    candidatesByEvent: List<List<ShakuhachiPitchSequenceCandidate>>,
    transitionBreaks: BooleanArray? = null,
  ): List<ShakuhachiPitchSequenceCandidate>? {
    require(observedMidiPositions.size == candidatesByEvent.size)
    require(transitionBreaks == null || transitionBreaks.size == observedMidiPositions.size)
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
              val movementCost =
                if (transitionBreaks?.get(eventIndex) == true) {
                  0
                } else {
                  transitionCost(previousCandidate.note, previousCandidate.register, candidate.note, candidate.register)
                }
              val cost =
                previousCost +
                  movementCost +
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
