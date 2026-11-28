package com.shaku.hero.viewmodel

import com.shaku.hero.audio.PitchContourPoint
import com.shaku.hero.audio.TRANSCRIPTION_REVIEW_CONFIDENCE_THRESHOLD
import com.shaku.hero.data.AnnotationReviewDecision
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import kotlin.math.abs
import kotlin.math.ln

internal enum class AnnotationReviewReason(
  val priorityWeight: Int,
  val title: String,
) {
  REST_WITH_PITCH_EVIDENCE(5, "Pitched evidence inside a rest"),
  LOW_DETECTOR_SUPPORT(4, "Low detector support"),
  POSSIBLE_OCTAVE_TRACK_JUMP(4, "Possible octave jump in selected F0 track"),
  AMBIGUOUS_PITCH_TABLE_IDENTITY(3, "Ambiguous pitch-table identity"),
  POSSIBLE_SAME_PITCH_REATTACK(3, "Possible missed re-attack or rest"),
  WEAK_BOUNDARY_SUPPORT(2, "Weak pitch support near event boundary"),
  VOICING_GAP_IN_NOTE(2, "Voicing gap inside a note"),
}

internal data class AnnotationReviewFlag(
  val eventIndex: Int,
  val priorityWeight: Int,
  val reasons: List<AnnotationReviewReason>,
  val evidence: List<String>,
)

internal object AnnotationReviewTriage {
  private const val MIN_PERIODICITY_SUPPORT = 0.5f
  private const val MIN_VOICING_GAP_SUPPORT = 0.3f
  private const val BOUNDARY_WINDOW_MS = 100.0
  private const val MAX_REATTACK_GAP_MS = 500.0
  private const val REATTACK_PITCH_TOLERANCE_CENTS = 100.0
  private const val OCTAVE_JUMP_MIN_CENTS = 1_050.0
  private const val OCTAVE_JUMP_MAX_CENTS = 1_350.0

  fun prioritize(
    notes: List<AnnotationNoteEvent>,
    contour: List<PitchContourPoint>,
  ): List<AnnotationReviewFlag> {
    if (notes.isEmpty()) return emptyList()
    val flags = ArrayList<AnnotationReviewFlag>()
    notes.forEachIndexed { eventIndex, event ->
      val reasons = ArrayList<AnnotationReviewReason>()
      val evidence = ArrayList<String>()
      val note = event.note
      val isPitchedEvent = note != null && note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END
      val detectorSupport = note?.transcriptionConfidence
      if (isPitchedEvent && detectorSupport != null && detectorSupport < TRANSCRIPTION_REVIEW_CONFIDENCE_THRESHOLD) {
        reasons.add(AnnotationReviewReason.LOW_DETECTOR_SUPPORT)
        evidence.add("Mean pYIN detector support is $detectorSupport; support is not an accuracy probability.")
      }

      val estimate = event.acousticPitchEstimate
      val tableAlternatives = estimate?.pitchTableAlternatives.orEmpty()
      if (isPitchedEvent && tableAlternatives.size > 1) {
        val alternatives =
          tableAlternatives.joinToString { alternative ->
            "${alternative.note.name} ${alternative.register.name}"
          }
        reasons.add(AnnotationReviewReason.AMBIGUOUS_PITCH_TABLE_IDENTITY)
        evidence.add("Pitch-table identities within 5 cents of the closest match: $alternatives.")
      }

      val eventStart = lowerBound(contour, event.startMs.toDouble() - BOUNDARY_WINDOW_MS)
      val eventEnd = lowerBound(contour, event.endMs.toDouble() + BOUNDARY_WINDOW_MS + 0.001)
      val nearbyPoints = contour.subList(eventStart, eventEnd)
      val insideStart = lowerBound(nearbyPoints, event.startMs.toDouble())
      val insideEnd = lowerBound(nearbyPoints, event.endMs.toDouble())
      val insidePoints = nearbyPoints.subList(insideStart, insideEnd)
      val isRest = note == null || note.note == ShakuhachiNote.REST

      if (insidePoints.isNotEmpty()) {
        val supportedFrames = insidePoints.count(::hasPitchSupport)
        if (isRest && supportedFrames >= 3) {
          reasons.add(AnnotationReviewReason.REST_WITH_PITCH_EVIDENCE)
          evidence.add(
            "Selected acoustic F0 has pYIN periodicity support in $supportedFrames frames inside this REST; this may be background or a harmonic, not a confirmed note.",
          )
        } else if (isPitchedEvent) {
          val weakFrames = insidePoints.count { point -> !hasVoicedTrack(point) }
          if (weakFrames >= 3 && weakFrames * 4 >= insidePoints.size) {
            reasons.add(AnnotationReviewReason.VOICING_GAP_IN_NOTE)
            evidence.add("The selected F0 track is absent or weak in $weakFrames of ${insidePoints.size} frames inside this note.")
          }
          val reattack = findSamePitchReturn(insidePoints)
          if (reattack != null) {
            reasons.add(AnnotationReviewReason.POSSIBLE_SAME_PITCH_REATTACK)
            evidence.add(
              "Selected F0 drops out for ${reattack.gapMs.toInt()} ms and returns near ${reattack.frequencyHz.toInt()} Hz; check for a missed same-pitch onset or brief rest.",
            )
          }
          val octaveJump = findOctaveJump(insidePoints)
          if (octaveJump != null) {
            reasons.add(AnnotationReviewReason.POSSIBLE_OCTAVE_TRACK_JUMP)
            evidence.add(
              "Adjacent selected acoustic F0 values jump from ${octaveJump.first.toInt()} Hz to ${octaveJump.second.toInt()} Hz; verify the track separately from the written pitch.",
            )
          }
          val weakBoundaries = weakBoundaries(contour, event.startMs.toDouble(), event.endMs.toDouble())
          if (weakBoundaries.isNotEmpty()) {
            reasons.add(AnnotationReviewReason.WEAK_BOUNDARY_SUPPORT)
            evidence.add(
              "Low selected-F0 periodicity support near the ${weakBoundaries.joinToString(
                " and ",
              )} boundary; the contour does not establish the exact note onset or release.",
            )
          }
        }
      }

      if (reasons.isNotEmpty()) {
        flags.add(
          AnnotationReviewFlag(
            eventIndex = eventIndex,
            priorityWeight = reasons.sumOf { reason -> reason.priorityWeight },
            reasons = reasons,
            evidence = evidence,
          ),
        )
      }
    }
    return flags.sortedWith(
      compareByDescending<AnnotationReviewFlag> { flag ->
        flag.priorityWeight
      }.thenBy { flag -> notes[flag.eventIndex].startMs },
    )
  }

  private data class PitchReturn(
    val gapMs: Double,
    val frequencyHz: Float,
  )

  private fun findSamePitchReturn(points: List<PitchContourPoint>): PitchReturn? {
    var lastVoiced: PitchContourPoint? = null
    var weakFrameCount = 0
    for (point in points) {
      if (!hasVoicedTrack(point)) {
        if (lastVoiced != null) weakFrameCount++
        continue
      }
      val beforeGap = lastVoiced
      if (beforeGap != null && weakFrameCount >= 2) {
        val gapMs = point.timeMs - beforeGap.timeMs
        val pitchChangeCents = centsBetween(beforeGap.frequencyHz ?: 0f, point.frequencyHz ?: 0f)
        if (gapMs in 20.0..MAX_REATTACK_GAP_MS && pitchChangeCents <= REATTACK_PITCH_TOLERANCE_CENTS) {
          return PitchReturn(gapMs, point.frequencyHz ?: 0f)
        }
      }
      lastVoiced = point
      weakFrameCount = 0
    }
    return null
  }

  private fun findOctaveJump(points: List<PitchContourPoint>): Pair<Float, Float>? {
    var previous: PitchContourPoint? = null
    for (point in points) {
      if (!hasPitchSupport(point)) {
        previous = null
        continue
      }
      val before = previous
      val beforeFrequency = before?.frequencyHz
      val frequency = point.frequencyHz
      if (beforeFrequency != null && frequency != null) {
        val cents = centsBetween(beforeFrequency, frequency)
        if (cents in OCTAVE_JUMP_MIN_CENTS..OCTAVE_JUMP_MAX_CENTS) return beforeFrequency to frequency
      }
      previous = point
    }
    return null
  }

  private fun weakBoundaries(
    contour: List<PitchContourPoint>,
    startMs: Double,
    endMs: Double,
  ): List<String> {
    val weak = ArrayList<String>(2)
    if (hasWeakBoundarySupport(contour, startMs)) weak.add("start")
    if (hasWeakBoundarySupport(contour, endMs)) weak.add("end")
    return weak
  }

  private fun hasWeakBoundarySupport(
    contour: List<PitchContourPoint>,
    boundaryMs: Double,
  ): Boolean {
    val start = lowerBound(contour, boundaryMs - BOUNDARY_WINDOW_MS)
    val end = lowerBound(contour, boundaryMs + BOUNDARY_WINDOW_MS + 0.001)
    if (end - start < 3) return false
    var supported = 0
    for (index in start until end) if (hasPitchSupport(contour[index])) supported++
    return supported * 2 < end - start
  }

  private fun hasVoicedTrack(point: PitchContourPoint): Boolean =
    point.frequencyHz != null && point.periodicityEvidence >= MIN_VOICING_GAP_SUPPORT

  private fun hasPitchSupport(point: PitchContourPoint): Boolean =
    point.frequencyHz != null && point.periodicityEvidence >= MIN_PERIODICITY_SUPPORT

  private fun centsBetween(
    firstHz: Float,
    secondHz: Float,
  ): Double {
    if (firstHz <= 0f || secondHz <= 0f) return Double.MAX_VALUE
    return abs(1_200.0 * ln(secondHz / firstHz) / ln(2.0))
  }

  private fun lowerBound(
    points: List<PitchContourPoint>,
    timeMs: Double,
  ): Int {
    var low = 0
    var high = points.size
    while (low < high) {
      val middle = (low + high) ushr 1
      if (points[middle].timeMs < timeMs) low = middle + 1 else high = middle
    }
    return low
  }
}

internal fun markChangedEventsCorrected(
  previousEvents: List<AnnotationNoteEvent>,
  updatedEvents: List<AnnotationNoteEvent>,
): List<AnnotationNoteEvent> {
  val previousKeys = previousEvents.mapTo(HashSet(previousEvents.size)) { event -> event.reviewContentKey() }
  return updatedEvents.map { event ->
    if (event.reviewContentKey() in previousKeys) {
      event
    } else {
      event.copy(reviewDecision = AnnotationReviewDecision.CORRECTED)
    }
  }
}

private data class ReviewContentKey(
  val startMs: Long,
  val endMs: Long,
  val note: ShakuhachiNote?,
  val register: ShakuhachiRegister?,
)

private fun AnnotationNoteEvent.reviewContentKey(): ReviewContentKey = ReviewContentKey(startMs, endMs, note?.note, note?.register)

internal fun annotationReviewQueueEventIndices(
  notes: List<AnnotationNoteEvent>,
  flags: List<AnnotationReviewFlag>,
  showAllEvents: Boolean,
): List<Int> =
  if (showAllEvents) {
    notes.indices.toList()
  } else {
    flags.filter { flag -> notes.getOrNull(flag.eventIndex)?.reviewDecision == null }.map { flag -> flag.eventIndex }
  }
