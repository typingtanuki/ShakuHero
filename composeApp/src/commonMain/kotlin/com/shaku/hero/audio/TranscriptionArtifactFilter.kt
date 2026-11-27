package com.shaku.hero.audio

import com.shaku.hero.data.MeriLevel
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val MAX_TRANSIENT_DURATION_MS = 80L
private const val MAX_TRANSITION_ORNAMENT_DURATION_MS = 80L

private const val MAX_SHORT_ARTIFACT_NOTE_UNITS = 2

internal fun filterShortPitchArtifacts(
  notes: List<ShakuhachiNoteWithRegister>,
  sixteenthNoteMs: Double,
): List<ShakuhachiNoteWithRegister> {
  if (notes.size < 2 || sixteenthNoteMs <= 0.0 || !sixteenthNoteMs.isFinite()) return notes
  val meriFiltered = mergeShortMeriShiftsIntoFollowing(notes, sixteenthNoteMs)
  return removeShortRegisterExcursions(meriFiltered, sixteenthNoteMs)
}

private fun mergeShortMeriShiftsIntoFollowing(
  notes: List<ShakuhachiNoteWithRegister>,
  sixteenthNoteMs: Double,
): List<ShakuhachiNoteWithRegister> {
  if (notes.size < 2) return notes
  val filtered = ArrayList<ShakuhachiNoteWithRegister>(notes.size)
  var index = 0
  while (index < notes.size) {
    val shortNote = notes[index]
    val followingNote = notes.getOrNull(index + 1)
    if (
      followingNote != null &&
      isTranscribablePitch(shortNote) &&
      isTranscribablePitch(followingNote) &&
      shortNote.register == followingNote.register &&
      (shortNote.note.meriLevel == MeriLevel.NONE) != (followingNote.note.meriLevel == MeriLevel.NONE) &&
      sameMouthPosition(shortNote.note, followingNote.note) &&
      noteDurationMs(shortNote, sixteenthNoteMs) <= MAX_SHORT_ARTIFACT_NOTE_UNITS * sixteenthNoteMs &&
      noteDurationMs(followingNote, sixteenthNoteMs) > noteDurationMs(shortNote, sixteenthNoteMs)
    ) {
      filtered.add(combineDurations(shortNote, followingNote))
      index += 2
    } else {
      filtered.add(shortNote)
      index++
    }
  }
  return filtered
}

private fun removeShortRegisterExcursions(
  notes: List<ShakuhachiNoteWithRegister>,
  sixteenthNoteMs: Double,
): List<ShakuhachiNoteWithRegister> {
  if (notes.size < 3) return notes
  val filtered = ArrayList<ShakuhachiNoteWithRegister>(notes.size)
  var index = 0
  while (index < notes.size) {
    val shortNote = notes[index]
    val previousNote = filtered.lastOrNull()
    val followingNote = notes.getOrNull(index + 1)
    if (
      previousNote != null &&
      followingNote != null &&
      isTranscribablePitch(previousNote) &&
      isTranscribablePitch(shortNote) &&
      isTranscribablePitch(followingNote) &&
      previousNote.register == followingNote.register &&
      shortNote.register != previousNote.register &&
      noteDurationMs(previousNote, sixteenthNoteMs) > noteDurationMs(shortNote, sixteenthNoteMs) &&
      noteDurationMs(followingNote, sixteenthNoteMs) > noteDurationMs(shortNote, sixteenthNoteMs) &&
      noteDurationMs(shortNote, sixteenthNoteMs) <= MAX_SHORT_ARTIFACT_NOTE_UNITS * sixteenthNoteMs
    ) {
      if (noteDurationMs(previousNote, sixteenthNoteMs) >= noteDurationMs(followingNote, sixteenthNoteMs)) {
        filtered[filtered.lastIndex] = combineDurations(previousNote, shortNote)
        index++
      } else {
        filtered.add(combineDurations(shortNote, followingNote))
        index += 2
      }
    } else {
      filtered.add(shortNote)
      index++
    }
  }
  return filtered
}

private fun sameMouthPosition(
  first: ShakuhachiNote,
  second: ShakuhachiNote,
): Boolean =
  first.intervalFromRo + meriLoweringSemitones(first.meriLevel) ==
    second.intervalFromRo + meriLoweringSemitones(second.meriLevel)

private fun meriLoweringSemitones(meriLevel: MeriLevel): Int =
  when (meriLevel) {
    MeriLevel.NONE -> 0
    MeriLevel.MERI -> 1
    MeriLevel.DAI_MERI -> 2
  }

private fun noteDurationMs(
  note: ShakuhachiNoteWithRegister,
  sixteenthNoteMs: Double,
): Double = note.measuredDurationMs?.toDouble() ?: note.noteDuration * sixteenthNoteMs

private fun combineDurations(
  shortNote: ShakuhachiNoteWithRegister,
  longerNote: ShakuhachiNoteWithRegister,
): ShakuhachiNoteWithRegister =
  longerNote.copy(
    noteDuration = shortNote.noteDuration + longerNote.noteDuration,
    measuredDurationMs =
      if (shortNote.measuredDurationMs != null && longerNote.measuredDurationMs != null) {
        shortNote.measuredDurationMs + longerNote.measuredDurationMs
      } else {
        null
      },
  )

internal fun mergeBriefPitchExcursions(
  notes: List<ShakuhachiNoteWithRegister>,
  sixteenthNoteMs: Double,
): List<ShakuhachiNoteWithRegister> {
  if (notes.size < 3 || sixteenthNoteMs <= 0.0 || !sixteenthNoteMs.isFinite()) return notes

  val maximumTransientDurationMs = (sixteenthNoteMs / 2.0).coerceAtMost(MAX_TRANSIENT_DURATION_MS.toDouble())
  val filtered = ArrayList<ShakuhachiNoteWithRegister>(notes.size)
  filtered.add(notes.first())
  var index = 1
  while (index < notes.size) {
    val previous = filtered.last()
    val transient = notes[index]
    val next = notes.getOrNull(index + 1)
    val previousSustained = noteDurationMs(previous, sixteenthNoteMs) > maximumTransientDurationMs
    val transientShort = noteDurationMs(transient, sixteenthNoteMs) <= maximumTransientDurationMs
    val nextSustained = next != null && noteDurationMs(next, sixteenthNoteMs) > maximumTransientDurationMs
    if (
      previousSustained &&
      previous.note != ShakuhachiNote.REST &&
      previous.note != ShakuhachiNote.PHRASE_END &&
      transientShort &&
      transient.note != ShakuhachiNote.REST &&
      transient.note != ShakuhachiNote.PHRASE_END &&
      next != null &&
      nextSustained &&
      next.note == previous.note &&
      next.register == previous.register
    ) {
      val measuredDurationMs =
        if (previous.measuredDurationMs != null && transient.measuredDurationMs != null && next.measuredDurationMs != null) {
          previous.measuredDurationMs + transient.measuredDurationMs + next.measuredDurationMs
        } else {
          previous.measuredDurationMs
        }
      filtered[filtered.lastIndex] =
        previous.copy(
          noteDuration = previous.noteDuration + transient.noteDuration + next.noteDuration,
          measuredDurationMs = measuredDurationMs,
        )
      index += 2
    } else {
      filtered.add(transient)
      index++
    }
  }
  return filtered
}

internal fun removeShortTransitionOrnaments(
  notes: List<ShakuhachiNoteWithRegister>,
  expectedQuarterNoteMs: Double,
): List<ShakuhachiNoteWithRegister> {
  if (notes.size < 3 || expectedQuarterNoteMs <= 0.0 || !expectedQuarterNoteMs.isFinite()) return notes
  val filtered = ArrayList<ShakuhachiNoteWithRegister>(notes.size)
  var index = 0
  while (index < notes.size) {
    val previous = notes.getOrNull(index - 1)
    val ornament = notes[index]
    val next = notes.getOrNull(index + 1)
    val ornamentDurationMs = ornament.measuredDurationMs
    if (
      previous != null &&
      next != null &&
      ornamentDurationMs != null &&
      ornamentDurationMs <= MAX_TRANSITION_ORNAMENT_DURATION_MS &&
      isTranscribablePitch(previous) &&
      isTranscribablePitch(ornament) &&
      isTranscribablePitch(next) &&
      ornament.note != previous.note &&
      ornament.note != next.note &&
      (previous.note != next.note || previous.register != next.register)
    ) {
      val nextDurationMs = next.measuredDurationMs
      filtered.add(
        next.copy(
          noteDuration =
            if (nextDurationMs == null) {
              next.noteDuration + ornament.noteDuration
            } else {
              ((nextDurationMs + ornamentDurationMs) / (expectedQuarterNoteMs / 4.0)).roundToInt().coerceAtLeast(1)
            },
          measuredDurationMs = nextDurationMs?.plus(ornamentDurationMs),
        ),
      )
      index += 2
    } else {
      filtered.add(ornament)
      index++
    }
  }
  return filtered
}

private fun isTranscribablePitch(note: ShakuhachiNoteWithRegister): Boolean =
  note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END

internal fun mergeShortPauses(
  notes: List<ShakuhachiNoteWithRegister>,
  quarterNoteMs: Double,
  timingUncertaintyMs: Double = 0.0,
): List<ShakuhachiNoteWithRegister> {
  if (
    notes.size < 3 ||
    quarterNoteMs <= 0.0 ||
    !quarterNoteMs.isFinite() ||
    timingUncertaintyMs < 0.0 ||
    !timingUncertaintyMs.isFinite()
  ) {
    return notes
  }
  val sixteenthNoteMs = quarterNoteMs / 4.0
  val result = ArrayList<ShakuhachiNoteWithRegister>(notes.size)
  for (index in notes.indices) {
    val note = notes[index]
    val previous = result.lastOrNull()
    val next = notes.getOrNull(index + 1)
    val isInteriorShortPause =
      note.note == ShakuhachiNote.REST &&
        (
          (note.measuredDurationMs?.toDouble() ?: note.noteDuration * sixteenthNoteMs) +
            timingUncertaintyMs
        ) < quarterNoteMs / 2.0 &&
        previous != null &&
        previous.note != ShakuhachiNote.REST &&
        previous.note != ShakuhachiNote.PHRASE_END &&
        next != null &&
        next.note != ShakuhachiNote.REST &&
        next.note != ShakuhachiNote.PHRASE_END
    if (isInteriorShortPause) {
      val previousNote = previous
      val previousDurationMs = previousNote.measuredDurationMs?.toDouble() ?: previousNote.noteDuration * sixteenthNoteMs
      val pauseDurationMs = note.measuredDurationMs?.toDouble() ?: note.noteDuration * sixteenthNoteMs
      val combinedDurationMs = previousDurationMs + pauseDurationMs
      val mergedDurationInSixteenths = (combinedDurationMs / sixteenthNoteMs).roundToInt()
      val minimumNoteDuration =
        if (previousNote.volumeFadeCount > 0 || previousNote.volumeCrescendoCount > 0) 4 else 1
      result[result.lastIndex] =
        previousNote.copy(
          noteDuration = mergedDurationInSixteenths.coerceAtLeast(minimumNoteDuration),
          measuredDurationMs = combinedDurationMs.roundToLong(),
        )
    } else {
      result.add(note)
    }
  }
  return result
}

internal fun removeSubSixteenthOrnaments(
  notes: List<ShakuhachiNoteWithRegister>,
  expectedQuarterNoteMs: Double,
  timingUncertaintyMs: Double = 0.0,
): List<ShakuhachiNoteWithRegister> {
  if (
    notes.isEmpty() ||
    expectedQuarterNoteMs <= 0.0 ||
    !expectedQuarterNoteMs.isFinite() ||
    timingUncertaintyMs < 0.0 ||
    !timingUncertaintyMs.isFinite()
  ) {
    return notes
  }

  fun durationMs(note: ShakuhachiNoteWithRegister): Double =
    note.measuredDurationMs?.toDouble() ?: note.noteDuration * expectedQuarterNoteMs / 4.0

  fun isPitch(note: ShakuhachiNoteWithRegister) = note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END

  val quarterCandidates =
    notes
      .mapNotNull { note ->
        val duration = durationMs(note)
        duration.takeIf { isPitch(note) && it in expectedQuarterNoteMs * 0.75..expectedQuarterNoteMs * 1.25 }
      }.sorted()
  val likelyQuarterNoteMs =
    if (quarterCandidates.isEmpty()) {
      expectedQuarterNoteMs
    } else {
      (quarterCandidates[(quarterCandidates.size - 1) / 2] + quarterCandidates[quarterCandidates.size / 2]) / 2.0
    }
  val sixteenthNoteMs = likelyQuarterNoteMs / 4.0
  val result = ArrayList<ShakuhachiNoteWithRegister>(notes.size)
  var pendingOrnamentMs = 0L
  var pendingOrnamentUnits = 0
  var mergeNextIfSamePitch = false

  fun addDuration(
    note: ShakuhachiNoteWithRegister,
    durationMs: Long,
  ) = note.copy(
    noteDuration =
      (
        ((note.measuredDurationMs?.toDouble() ?: note.noteDuration * expectedQuarterNoteMs / 4.0) + durationMs) /
          (expectedQuarterNoteMs / 4.0)
      ).roundToInt().coerceAtLeast(1),
    measuredDurationMs =
      (note.measuredDurationMs?.toDouble() ?: note.noteDuration * expectedQuarterNoteMs / 4.0).roundToLong() + durationMs,
  )

  notes.forEach { note ->
    val duration = durationMs(note)
    if (isPitch(note) && duration + timingUncertaintyMs < sixteenthNoteMs) {
      val previous = result.lastOrNull()
      if (previous != null && isPitch(previous)) {
        result[result.lastIndex] = addDuration(previous, duration.roundToLong())
      } else {
        pendingOrnamentMs += duration.roundToLong()
        pendingOrnamentUnits += note.noteDuration
      }
      mergeNextIfSamePitch = true
      return@forEach
    }

    val noteWithPendingDuration =
      if (pendingOrnamentUnits > 0 && note.note != ShakuhachiNote.PHRASE_END) {
        val pendingMs = pendingOrnamentMs
        pendingOrnamentMs = 0L
        pendingOrnamentUnits = 0
        addDuration(note, pendingMs)
      } else {
        if (note.note == ShakuhachiNote.PHRASE_END && pendingOrnamentUnits > 0) {
          result.add(
            ShakuhachiNoteWithRegister(
              note = ShakuhachiNote.REST,
              register = note.register,
              noteDuration = (pendingOrnamentMs / (expectedQuarterNoteMs / 4.0)).roundToInt().coerceAtLeast(1),
              measuredDurationMs = pendingOrnamentMs,
            ),
          )
          pendingOrnamentMs = 0L
          pendingOrnamentUnits = 0
        }
        note
      }
    val previous = result.lastOrNull()
    if (
      mergeNextIfSamePitch &&
      previous != null &&
      isPitch(previous) &&
      previous.note == noteWithPendingDuration.note &&
      previous.register == noteWithPendingDuration.register
    ) {
      val combinedDurationMs =
        (previous.measuredDurationMs?.toDouble() ?: previous.noteDuration * expectedQuarterNoteMs / 4.0) +
          durationMs(noteWithPendingDuration)
      result[result.lastIndex] =
        previous.copy(
          noteDuration = (combinedDurationMs / (expectedQuarterNoteMs / 4.0)).roundToInt().coerceAtLeast(1),
          measuredDurationMs = combinedDurationMs.roundToLong(),
        )
    } else {
      result.add(noteWithPendingDuration)
    }
    mergeNextIfSamePitch = false
  }

  if (pendingOrnamentUnits > 0) {
    if (result.isEmpty()) {
      result.add(
        ShakuhachiNoteWithRegister(
          note = ShakuhachiNote.REST,
          register = notes.first().register,
          noteDuration = (pendingOrnamentMs / (expectedQuarterNoteMs / 4.0)).roundToInt().coerceAtLeast(1),
          measuredDurationMs = pendingOrnamentMs,
        ),
      )
    } else {
      val last = result.last()
      if (last.note == ShakuhachiNote.PHRASE_END) {
        result.add(
          result.lastIndex,
          ShakuhachiNoteWithRegister(
            note = ShakuhachiNote.REST,
            register = last.register,
            noteDuration = (pendingOrnamentMs / (expectedQuarterNoteMs / 4.0)).roundToInt().coerceAtLeast(1),
            measuredDurationMs = pendingOrnamentMs,
          ),
        )
      } else {
        result[result.lastIndex] = addDuration(last, pendingOrnamentMs)
      }
    }
  }
  return result
}
