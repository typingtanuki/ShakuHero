package com.shaku.hero.data.notation

import com.shaku.hero.data.SongTimeSignatureChange
import com.shaku.hero.data.TimeSignature
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.roundToInt

/**
 * Provides utility functions for calculating musical measure boundaries and rendering information.
 *
 * This object handles the conversion between musical time (beats, measures) and
 * display positions, accounting for different time signatures and note durations.
 */
object MeasureCalculator {
  data class RenderInfo(
    val elementIndex: Int,
    val noteIndex: Int,
    val isPause: Boolean,
    val barAfterThis: Boolean,
  )

  /**
   * Provides rendering information for each element (note or pause) in the score.
   *
   * Use this function to determine which elements should have bar lines rendered after them.
   * The result tracks each element's position in the flat elements list (notes + pauses).
   *
   * @param notes The list of Shakuhachi notes with their durations.
   * @param timeSignature The time signature defining measure lengths.
   * @return A list of RenderInfo, one for each element in the flattened notes list.
   */
  fun getRenderInfo(
    notes: List<ShakuhachiNoteWithRegister>,
    timeSignature: TimeSignature,
  ): List<RenderInfo> = getRenderInfo(notes, timeSignature, emptyList())

  fun getRenderInfo(
    notes: List<ShakuhachiNoteWithRegister>,
    timeSignature: TimeSignature,
    changes: List<SongTimeSignatureChange>,
  ): List<RenderInfo> {
    if (notes.isEmpty()) return emptyList()

    val result = mutableListOf<RenderInfo>()
    var cumulativeDuration = 0
    val measureBoundaries = getMeasureBoundaries(notes, timeSignature, changes)
    var elementIndex = 0

    notes.forEachIndexed { noteIndex, note ->
      val noteDuration = note.noteDuration

      cumulativeDuration += noteDuration
      val barAfterNote = measureBoundaries.any { it == cumulativeDuration }

      result.add(
        RenderInfo(
          elementIndex = elementIndex,
          noteIndex = noteIndex,
          isPause = note.note == com.shaku.hero.data.ShakuhachiNote.REST,
          barAfterThis = barAfterNote,
        ),
      )
      elementIndex++
    }

    return result
  }

  /**
   * Represents a segment of a note that has been split across a measure boundary.
   *
   * In Western notation, notes that cross measure boundaries are split into multiple
   * tied segments. This data class represents one such segment.
   *
   * @property originalNoteIndex The index of the original unsplit note.
   * @property noteDuration Duration of this segment in sixteenth notes.
   * @property isFirst True if this is the first segment of the original note.
   * @property isLast True if this is the last segment of the original note.
   */
  data class TiedNoteSegment(
    val originalNoteIndex: Int,
    val noteDuration: Int,
    val isFirst: Boolean,
    val isLast: Boolean,
  )

  /**
   * Calculates how notes should be split when they cross measure boundaries.
   *
   * In Western musical notation, a note that spans across a bar line must be split
   * into multiple tied notes. This function determines those split points.
   *
   * @param notes The list of Shakuhachi notes with their durations.
   * @param timeSignature The time signature defining measure lengths.
   * @return A map where keys are original note indices, and values are lists of segments.
   */
  fun getTiedNoteSegments(
    notes: List<ShakuhachiNoteWithRegister>,
    timeSignature: TimeSignature,
  ): Map<Int, List<TiedNoteSegment>> = getTiedNoteSegments(notes, timeSignature, emptyList())

  fun getTiedNoteSegments(
    notes: List<ShakuhachiNoteWithRegister>,
    timeSignature: TimeSignature,
    changes: List<SongTimeSignatureChange>,
  ): Map<Int, List<TiedNoteSegment>> {
    if (notes.isEmpty()) return emptyMap()

    val result = mutableMapOf<Int, MutableList<TiedNoteSegment>>()
    var cumulativeDuration = 0
    val measureBoundaries = getMeasureBoundaries(notes, timeSignature, changes)

    notes.forEachIndexed { index, note ->
      val noteTotal = note.noteDuration
      val noteEnd = cumulativeDuration + noteTotal
      val splitPoints = measureBoundaries.filter { it > cumulativeDuration && it < noteEnd }

      if (splitPoints.isNotEmpty() && noteTotal > 0) {
        val segments = mutableListOf<TiedNoteSegment>()
        var segmentStart = cumulativeDuration
        (splitPoints + noteEnd).forEachIndexed { splitIndex, segmentEnd ->
          segments.add(
            TiedNoteSegment(
              originalNoteIndex = index,
              noteDuration = segmentEnd - segmentStart,
              isFirst = splitIndex == 0,
              isLast = splitIndex == splitPoints.size,
            ),
          )
          segmentStart = segmentEnd
        }

        if (segments.size > 1) {
          result[index] = segments
        }
      }

      cumulativeDuration += noteTotal
    }

    return result
  }

  fun getMeasureBoundaries(
    notes: List<ShakuhachiNoteWithRegister>,
    initialTimeSignature: TimeSignature,
    changes: List<SongTimeSignatureChange>,
  ): List<Int> {
    val totalDuration = notes.sumOf { it.noteDuration }
    if (totalDuration <= 0) return emptyList()
    val orderedChanges = changes.sortedBy { it.positionInSixteenths }
    val boundaries = mutableListOf<Int>()
    var signature = initialTimeSignature
    var changeIndex = 0
    var position = 0

    while (changeIndex < orderedChanges.size && orderedChanges[changeIndex].positionInSixteenths <= 0.0) {
      signature = orderedChanges[changeIndex].timeSignature
      changeIndex++
    }
    while (position < totalDuration) {
      val nextChange = orderedChanges.getOrNull(changeIndex)
      val nextMeasure = position + signature.sixteenthNotesPerMeasure
      if (nextChange != null && nextChange.positionInSixteenths.roundToInt() <= nextMeasure) {
        val changePosition = nextChange.positionInSixteenths.roundToInt().coerceAtLeast(position)
        if (changePosition > position) boundaries.add(changePosition)
        position = changePosition
        signature = nextChange.timeSignature
        changeIndex++
        while (changeIndex < orderedChanges.size && orderedChanges[changeIndex].positionInSixteenths.roundToInt() <= position) {
          signature = orderedChanges[changeIndex].timeSignature
          changeIndex++
        }
      } else {
        position = nextMeasure
        if (position <= totalDuration) boundaries.add(position)
      }
    }
    return boundaries
  }
}
