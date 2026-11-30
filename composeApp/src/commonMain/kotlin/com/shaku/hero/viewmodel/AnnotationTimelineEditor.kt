package com.shaku.hero.viewmodel

import com.shaku.hero.audio.AcousticPitchEstimate
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

internal object AnnotationTimelineEditor {
  fun fromTranscription(
    notes: List<ShakuhachiNoteWithRegister>,
    bpm: Int,
    durationMs: Long,
    leadingSilenceMs: Long,
    notePitchEstimates: List<AcousticPitchEstimate?> = emptyList(),
  ): List<AnnotationNoteEvent> {
    val events = mutableListOf<AnnotationNoteEvent>()
    var cursorMs = leadingSilenceMs.coerceIn(0L, durationMs)
    if (cursorMs > 0L) events.add(AnnotationNoteEvent(0L, cursorMs, null))
    notes.forEachIndexed { index, note ->
      if (cursorMs < durationMs) {
        val noteDurationMs =
          (note.measuredDurationMs ?: note.noteDuration * 60_000L / (bpm * 4L)).coerceAtLeast(1L)
        val endMs = (cursorMs + noteDurationMs).coerceAtMost(durationMs)
        events.add(
          AnnotationNoteEvent(
            startMs = cursorMs,
            endMs = endMs,
            note = if (note.note == ShakuhachiNote.REST) null else note,
            acousticPitchEstimate = notePitchEstimates.getOrNull(index),
          ),
        )
        cursorMs = endMs
      }
    }
    return events
  }

  fun fromScore(
    song: ShakuhachiSong,
    bpm: Int,
    startOffsetMs: Long,
  ): List<AnnotationNoteEvent> {
    require(bpm > 0)
    val events = ArrayList<AnnotationNoteEvent>(song.notes.size)
    var sequentialStart = 0.0
    song.notes.forEachIndexed { index, note ->
      val start =
        if (song.kinkoScoreTiming == null) {
          sequentialStart
        } else {
          song.noteStartInSixteenths(index)
        }
      val duration = song.noteDurationInSixteenths(index)
      val end = start + duration
      if (note.note != ShakuhachiNote.PHRASE_END && duration > 0.0) {
        val startMs = startOffsetMs + song.durationMsAt(0.0, start, bpm.toFloat())
        val endMs = startOffsetMs + song.durationMsAt(0.0, end, bpm.toFloat())
        if (endMs > startMs) {
          events.add(AnnotationNoteEvent(startMs, endMs, note.takeUnless { it.note == ShakuhachiNote.REST }))
        }
      }
      sequentialStart = end
    }
    return events
  }

  private data class ScorePass(
    val startMs: Long,
    val endMs: Long,
  )

  // Approximate opening and ending landmarks measured on the first two passes of the bundled WAVs.
  private val gotScorePasses =
    mapOf(
      "lament-of-the-storm" to listOf(ScorePass(2_700L, 51_800L), ScorePass(55_300L, 95_000L)),
      "shadows-in-the-fog" to listOf(ScorePass(2_400L, 63_200L), ScorePass(66_400L, 124_900L)),
      "sun-warm-embrace" to listOf(ScorePass(1_500L, 58_700L), ScorePass(61_100L, 115_000L)),
    )

  fun usesHumanScorePlayback(songId: String): Boolean = songId in gotScorePasses

  fun fromHumanReference(
    song: ShakuhachiSong,
    bpm: Int,
    startOffsetMs: Long,
  ): List<AnnotationNoteEvent> {
    val passes = gotScorePasses[song.id] ?: return fromScore(song, bpm, startOffsetMs)
    val score = fromScore(song, bpm, 0L)
    if (score.isEmpty()) return score
    val start = score.minOf { it.startMs }
    val duration = score.maxOf { it.endMs } - start
    return buildList(score.size * passes.size) {
      for (pass in passes) {
        val scale = (pass.endMs - pass.startMs).toDouble() / duration
        for (event in score) {
          add(
            event.copy(
              startMs = pass.startMs + ((event.startMs - start) * scale).roundToLong(),
              endMs = pass.startMs + ((event.endMs - start) * scale).roundToLong(),
            ),
          )
        }
      }
    }
  }

  fun split(
    events: List<AnnotationNoteEvent>,
    positionMs: Long,
  ): List<AnnotationNoteEvent> {
    val index = events.indexOfFirst { event -> positionMs > event.startMs && positionMs < event.endMs }
    if (index < 0 || !canSplitAt(events, index, positionMs)) return events
    val event = events[index]
    val splitProgress = (positionMs - event.startMs).toDouble() / (event.endMs - event.startMs)
    return events.toMutableList().apply {
      this[index] = eventWithDuration(event, event.startMs, positionMs, 0.0, splitProgress)
      add(index + 1, eventWithDuration(event, positionMs, event.endMs, splitProgress, 1.0))
    }
  }

  fun canSplitAtMidpoint(
    events: List<AnnotationNoteEvent>,
    eventIndex: Int,
  ): Boolean {
    val event = events.getOrNull(eventIndex) ?: return false
    val midpointMs = event.startMs + (event.endMs - event.startMs) / 2L
    return canSplitAt(events, eventIndex, midpointMs)
  }

  fun canSplitAt(
    events: List<AnnotationNoteEvent>,
    eventIndex: Int,
    positionMs: Long,
  ): Boolean {
    val event = events.getOrNull(eventIndex) ?: return false
    return positionMs > event.startMs &&
      positionMs < event.endMs &&
      positionMs - event.startMs >= MIN_SEGMENT_MS &&
      event.endMs - positionMs >= MIN_SEGMENT_MS
  }

  fun mergeAtBoundary(
    events: List<AnnotationNoteEvent>,
    boundaryIndex: Int,
  ): List<AnnotationNoteEvent> {
    if (boundaryIndex <= 0 || boundaryIndex >= events.size) return events
    val left = events[boundaryIndex - 1]
    val right = events[boundaryIndex]
    val leftNote = left.note
    val rightNote = right.note
    val leftHasRamp = leftNote?.hasVolumeRamp() == true
    val rightHasRamp = rightNote?.hasVolumeRamp() == true
    if (leftHasRamp || rightHasRamp) {
      if (
        leftNote == null ||
        rightNote == null ||
        !leftHasRamp ||
        !rightHasRamp ||
        left.endMs != right.startMs ||
        leftNote.note != rightNote.note ||
        leftNote.register != rightNote.register
      ) {
        return events
      }
    }

    val mergedVolumeNote =
      if (leftHasRamp && rightHasRamp) {
        val leftRampNote = checkNotNull(leftNote)
        val rightRampNote = checkNotNull(rightNote)
        val leftDurationMs = (left.endMs - left.startMs).coerceAtLeast(1L).toDouble()
        val rightDurationMs = (right.endMs - right.startMs).coerceAtLeast(1L).toDouble()
        val startVolume = leftRampNote.volumeAtProgress(0.0)
        val leftEndVolume = leftRampNote.volumeAtProgress(1.0)
        val rightStartVolume = rightRampNote.volumeAtProgress(0.0)
        val endVolume = rightRampNote.volumeAtProgress(1.0)
        val leftSlope = (leftEndVolume - startVolume).toDouble() / leftDurationMs
        val rightSlope = (endVolume - rightStartVolume).toDouble() / rightDurationMs
        if (
          abs(leftEndVolume - rightStartVolume) > 0.0001f ||
          abs(leftSlope - rightSlope) > 0.000001
        ) {
          return events
        }
        leftRampNote.copy(
          volume = startVolume,
          endVolume = endVolume,
          volumeFadeCount = 0,
          volumeCrescendoCount = 0,
        )
      } else {
        leftNote
      }
    val mergedNote =
      mergedVolumeNote?.copy(
        noteDuration = (leftNote?.noteDuration ?: 0) + (rightNote?.noteDuration ?: 0),
        measuredDurationMs = right.endMs - left.startMs,
      )
    return events.toMutableList().apply {
      this[boundaryIndex - 1] =
        left.copy(
          endMs = right.endMs,
          note = mergedNote,
          acousticPitchEstimate = null,
        )
      removeAt(boundaryIndex)
    }
  }

  fun changeNote(
    events: List<AnnotationNoteEvent>,
    eventIndex: Int,
    note: ShakuhachiNote,
    register: ShakuhachiRegister,
  ): List<AnnotationNoteEvent> {
    if (eventIndex !in events.indices || note == ShakuhachiNote.REST) return events
    val event = events[eventIndex]
    val replacement =
      ShakuhachiNoteWithRegister(
        note = note,
        register = register,
        noteDuration = event.note?.noteDuration ?: 1,
        measuredDurationMs = event.endMs - event.startMs,
      )
    return events.toMutableList().apply { this[eventIndex] = event.copy(note = replacement) }
  }

  fun setRest(
    events: List<AnnotationNoteEvent>,
    eventIndex: Int,
  ): List<AnnotationNoteEvent> {
    val event = events.getOrNull(eventIndex) ?: return events
    if (event.note == null) return events
    return events.toMutableList().apply { this[eventIndex] = event.copy(note = null) }
  }

  fun setBounds(
    events: List<AnnotationNoteEvent>,
    eventIndex: Int,
    startMs: Long,
    endMs: Long,
    durationMs: Long,
  ): List<AnnotationNoteEvent> {
    val event = events.getOrNull(eventIndex) ?: return events
    if (startMs < 0L || endMs <= startMs || endMs - startMs < MIN_SEGMENT_MS || endMs > durationMs) return events
    if (eventIndex > 0 && startMs < events[eventIndex - 1].endMs) return events
    if (eventIndex < events.lastIndex && endMs > events[eventIndex + 1].startMs) return events
    if (startMs == event.startMs && endMs == event.endMs) return events
    return events.toMutableList().apply {
      this[eventIndex] = eventWithDuration(event, startMs, endMs)
    }
  }

  fun deleteNote(
    events: List<AnnotationNoteEvent>,
    eventIndex: Int,
    bpm: Int,
  ): List<AnnotationNoteEvent> {
    if (eventIndex <= 0 || eventIndex !in events.indices || events[eventIndex].note == null || bpm <= 0) return events

    val previous = events[eventIndex - 1]
    val deleted = events[eventIndex]
    val mergedEndMs = deleted.endMs
    val mergedDurationMs = mergedEndMs - previous.startMs
    val mergedNote =
      previous.note
        ?.volumeSegment(0.0, 1.0)
        ?.copy(
          noteDuration = (mergedDurationMs * bpm / 15_000.0).roundToInt().coerceAtLeast(1),
          measuredDurationMs = mergedDurationMs,
        )
    return events.toMutableList().apply {
      this[eventIndex - 1] =
        previous.copy(
          endMs = mergedEndMs,
          note = mergedNote,
          acousticPitchEstimate = null,
        )
      removeAt(eventIndex)
    }
  }

  fun shiftStart(
    events: List<AnnotationNoteEvent>,
    eventIndex: Int,
    direction: Int,
  ): List<AnnotationNoteEvent> = shiftBoundary(events, eventIndex, direction, isStart = true)

  fun shiftEnd(
    events: List<AnnotationNoteEvent>,
    eventIndex: Int,
    direction: Int,
    durationMs: Long,
  ): List<AnnotationNoteEvent> = shiftBoundary(events, eventIndex, direction, isStart = false, durationMs = durationMs)

  private fun shiftBoundary(
    events: List<AnnotationNoteEvent>,
    eventIndex: Int,
    direction: Int,
    isStart: Boolean,
    durationMs: Long = Long.MAX_VALUE,
  ): List<AnnotationNoteEvent> {
    if (eventIndex !in events.indices || direction !in -1..1 || direction == 0) return events
    val event = events[eventIndex]
    val boundaryMs = (if (isStart) event.startMs else event.endMs) + direction * BOUNDARY_SHIFT_MS
    if (isStart) {
      if (boundaryMs < 0L || boundaryMs > event.endMs - MIN_SEGMENT_MS) return events
      if (eventIndex > 0) {
        val previous = events[eventIndex - 1]
        if (boundaryMs < previous.startMs + MIN_SEGMENT_MS) return events
        return events.toMutableList().apply {
          this[eventIndex - 1] = eventWithDuration(previous, previous.startMs, boundaryMs)
          this[eventIndex] = eventWithDuration(event, boundaryMs, event.endMs)
        }
      }
      return events.toMutableList().apply {
        this[eventIndex] = eventWithDuration(event, boundaryMs, event.endMs)
      }
    }

    if (boundaryMs < event.startMs + MIN_SEGMENT_MS || boundaryMs > durationMs) return events
    if (eventIndex < events.lastIndex) {
      val next = events[eventIndex + 1]
      if (boundaryMs > next.endMs - MIN_SEGMENT_MS) return events
      return events.toMutableList().apply {
        this[eventIndex] = eventWithDuration(event, event.startMs, boundaryMs)
        this[eventIndex + 1] = eventWithDuration(next, boundaryMs, next.endMs)
      }
    }
    return events.toMutableList().apply {
      this[eventIndex] = eventWithDuration(event, event.startMs, boundaryMs)
    }
  }

  private val BOUNDARY_SHIFT_MS = (60_000.0 / (ANNOTATION_BPM * 16.0)).roundToInt().toLong()

  private fun eventWithDuration(
    event: AnnotationNoteEvent,
    startMs: Long,
    endMs: Long,
    startProgressInNote: Double = 0.0,
    endProgressInNote: Double = 1.0,
  ): AnnotationNoteEvent {
    val durationRatio = (endMs - startMs).toFloat() / (event.endMs - event.startMs).coerceAtLeast(1L)
    return event.copy(
      startMs = startMs,
      endMs = endMs,
      acousticPitchEstimate = null,
      note =
        event.note
          ?.volumeSegment(startProgressInNote, endProgressInNote)
          ?.copy(
            noteDuration = (event.note.noteDuration * durationRatio).roundToInt().coerceAtLeast(1),
            measuredDurationMs = endMs - startMs,
          ),
    )
  }

  private const val MIN_SEGMENT_MS = 50L
}
