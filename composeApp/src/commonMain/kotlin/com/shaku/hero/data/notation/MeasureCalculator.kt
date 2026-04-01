package com.shaku.hero.data.notation

import com.shaku.hero.data.TimeSignature
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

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
  ): List<RenderInfo> {
    if (notes.isEmpty()) return emptyList()

    val result = mutableListOf<RenderInfo>()
    var cumulativeDuration = 0
    val sixteenthsPerMeasure = timeSignature.sixteenthNotesPerMeasure
    var elementIndex = 0

    notes.forEachIndexed { noteIndex, note ->
      val noteDuration = note.noteDuration

      cumulativeDuration += noteDuration
      val barAfterNote = cumulativeDuration > 0 && cumulativeDuration % sixteenthsPerMeasure == 0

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
  ): Map<Int, List<TiedNoteSegment>> {
    if (notes.isEmpty()) return emptyMap()

    val result = mutableMapOf<Int, MutableList<TiedNoteSegment>>()
    var cumulativeDuration = 0
    val sixteenthsPerMeasure = timeSignature.sixteenthNotesPerMeasure

    notes.forEachIndexed { index, note ->
      val noteTotal = note.noteDuration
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
