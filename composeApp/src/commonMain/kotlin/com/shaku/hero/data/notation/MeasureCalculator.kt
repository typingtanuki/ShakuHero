package com.shaku.hero.data.notation

import com.shaku.hero.data.TimeSignature
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

/**
 * Represents a measure boundary in a musical score.
 *
 * @property noteIndex The index of the note at or before this boundary.
 * @property cumulativeDuration Total duration (in sixteenth notes) at this boundary.
 * @property isEndOfMeasure True if this boundary marks the end of a complete measure.
 */
data class MeasureBoundary(
  val noteIndex: Int,
  val cumulativeDuration: Int,
  val isEndOfMeasure: Boolean,
)

/**
 * Provides utility functions for calculating musical measure boundaries and rendering information.
 *
 * This object handles the conversion between musical time (beats, measures) and
 * display positions, accounting for different time signatures and note durations.
 */
object MeasureCalculator {
  /**
   * Calculates all measure boundaries for a sequence of notes.
   *
   * @param notes The list of Shakuhachi notes with their durations.
   * @param timeSignature The time signature defining measure lengths.
   * @return A list of MeasureBoundary objects indicating where measures begin and end.
   */
  fun calculateBoundaries(
    notes: List<ShakuhachiNoteWithRegister>,
    timeSignature: TimeSignature,
  ): List<MeasureBoundary> {
    if (notes.isEmpty()) return emptyList()

    val boundaries = mutableListOf<MeasureBoundary>()
    var cumulativeDuration = 0
    val sixteenthsPerMeasure = timeSignature.sixteenthNotesPerMeasure

    notes.forEachIndexed { index, note ->
      val noteTotal = note.noteDuration + note.pauseDuration

      if (cumulativeDuration > 0 && cumulativeDuration % sixteenthsPerMeasure == 0) {
        boundaries.add(
          MeasureBoundary(
            noteIndex = index,
            cumulativeDuration = cumulativeDuration,
            isEndOfMeasure = true,
          ),
        )
      }

      cumulativeDuration += noteTotal
    }

    val lastCumulative = cumulativeDuration
    if (lastCumulative > 0 && lastCumulative % sixteenthsPerMeasure != 0) {
      val lastMeasureEnd = (lastCumulative / sixteenthsPerMeasure + 1) * sixteenthsPerMeasure
      boundaries.add(
        MeasureBoundary(
          noteIndex = notes.size,
          cumulativeDuration = lastMeasureEnd,
          isEndOfMeasure = false,
        ),
      )
    }

    return boundaries
  }

  /**
   * Returns the set of note indices where a measure ends.
   *
   * @param notes The list of Shakuhachi notes with their durations.
   * @param timeSignature The time signature defining measure lengths.
   * @return A set of note indices that mark the end of a measure.
   */
  fun getMeasureEndPositions(
    notes: List<ShakuhachiNoteWithRegister>,
    timeSignature: TimeSignature,
  ): Set<Int> {
    if (notes.isEmpty()) return emptySet()

    val positions = mutableSetOf<Int>()
    var cumulativeDuration = 0
    val sixteenthsPerMeasure = timeSignature.sixteenthNotesPerMeasure

    notes.forEachIndexed { index, note ->
      val noteTotal = note.noteDuration + note.pauseDuration
      cumulativeDuration += noteTotal

      if (cumulativeDuration > 0 && cumulativeDuration % sixteenthsPerMeasure == 0) {
        positions.add(index)
      }
    }

    return positions
  }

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
  data class RenderInfo(
    val elementIndex: Int,
    val noteIndex: Int,
    val isPause: Boolean,
    val barAfterThis: Boolean,
  )

  fun getRenderInfo(
    notes: List<ShakuhachiNoteWithRegister>,
    timeSignature: TimeSignature,
  ): List<RenderInfo> {
    if (notes.isEmpty()) return emptyList()

    val result = mutableListOf<RenderInfo>()
    var cumulativeDuration = 0
    val sixteenthsPerMeasure = timeSignature.sixteenthNotesPerMeasure
    var elementIndex = 0

    notes.forEachIndexed { noteIndex, note ->
      val noteDuration = note.noteDuration
      val pauseDuration = note.pauseDuration

      cumulativeDuration += noteDuration
      val barAfterNote = cumulativeDuration > 0 && cumulativeDuration % sixteenthsPerMeasure == 0

      result.add(
        RenderInfo(
          elementIndex = elementIndex,
          noteIndex = noteIndex,
          isPause = false,
          barAfterThis = barAfterNote,
        ),
      )
      elementIndex++

      if (pauseDuration > 0) {
        cumulativeDuration += pauseDuration
        val barAfterPause = cumulativeDuration > 0 && cumulativeDuration % sixteenthsPerMeasure == 0

        if (barAfterPause) {
          result.add(
            RenderInfo(
              elementIndex = elementIndex,
              noteIndex = noteIndex,
              isPause = true,
              barAfterThis = true,
            ),
          )
        } else {
          result.add(
            RenderInfo(
              elementIndex = elementIndex,
              noteIndex = noteIndex,
              isPause = true,
              barAfterThis = false,
            ),
          )
        }
        elementIndex++
      }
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
  ): Map<Int, List<TiedNoteSegment>> {
    if (notes.isEmpty()) return emptyMap()

    val result = mutableMapOf<Int, MutableList<TiedNoteSegment>>()
    var cumulativeDuration = 0
    val sixteenthsPerMeasure = timeSignature.sixteenthNotesPerMeasure

    notes.forEachIndexed { index, note ->
      val noteTotal = note.noteDuration + note.pauseDuration
      val noteStartInMeasure = cumulativeDuration % sixteenthsPerMeasure
      val noteEndInMeasure = noteStartInMeasure + noteTotal

      if (noteEndInMeasure > sixteenthsPerMeasure && noteTotal > 0) {
        val segments = mutableListOf<TiedNoteSegment>()
        var remainingDuration = noteTotal
        var positionInNote = 0

        while (positionInNote < noteTotal) {
          val positionInMeasure = (noteStartInMeasure + positionInNote) % sixteenthsPerMeasure
          val spaceInCurrentMeasure = sixteenthsPerMeasure - positionInMeasure
          val segmentDuration = minOf(remainingDuration, spaceInCurrentMeasure)
          val isFirst = positionInNote == 0
          val isLast = positionInNote + segmentDuration >= noteTotal

          segments.add(
            TiedNoteSegment(
              originalNoteIndex = index,
              noteDuration = segmentDuration,
              isFirst = isFirst,
              isLast = isLast,
            ),
          )

          positionInNote += segmentDuration
          remainingDuration -= segmentDuration
        }

        if (segments.size > 1) {
          result[index] = segments
        }
      }

      cumulativeDuration += noteTotal
    }

    return result
  }
}
