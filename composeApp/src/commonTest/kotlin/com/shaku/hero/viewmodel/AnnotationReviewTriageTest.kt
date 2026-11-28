package com.shaku.hero.viewmodel

import com.shaku.hero.audio.AcousticPitchEstimate
import com.shaku.hero.audio.PitchContourPoint
import com.shaku.hero.audio.PitchIdentityAlternative
import com.shaku.hero.data.AnnotationReviewDecision
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AnnotationReviewTriageTest {
  @Test
  fun prioritizesActionableFlagsWithoutTreatingSupportAsAccuracy() {
    val rest = AnnotationNoteEvent(0L, 100L, null)
    val weakNote = AnnotationNoteEvent(200L, 300L, note(0.2f))
    val contour = listOf(PitchContourPoint(25.0, 440f, 0.8f), PitchContourPoint(50.0, 440f, 0.8f), PitchContourPoint(75.0, 440f, 0.8f))

    val flags = AnnotationReviewTriage.prioritize(listOf(rest, weakNote), contour)

    assertEquals(listOf(0, 1), flags.map { flag -> flag.eventIndex })
    assertTrue(AnnotationReviewReason.REST_WITH_PITCH_EVIDENCE in flags[0].reasons)
    assertTrue(AnnotationReviewReason.LOW_DETECTOR_SUPPORT in flags[1].reasons)
    assertTrue(flags[1].evidence.any { detail -> "not an accuracy probability" in detail })
  }

  @Test
  fun keepsAcousticTrackAndPitchTableAlternativesAsDifferentEvidence() {
    val estimate =
      AcousticPitchEstimate(
        medianFrequencyHz = 440f,
        pitchTableAlternatives =
          listOf(
            PitchIdentityAlternative(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 440f, 0f),
            PitchIdentityAlternative(ShakuhachiNote.RE, ShakuhachiRegister.KAN, 441f, 4f),
          ),
      )
    val noteEvent = AnnotationNoteEvent(0L, 100L, note(0.8f), estimate)
    val contour = listOf(PitchContourPoint(25.0, 440f, 0.8f), PitchContourPoint(50.0, 880f, 0.8f), PitchContourPoint(75.0, 880f, 0.8f))

    val flag = AnnotationReviewTriage.prioritize(listOf(noteEvent), contour).single()

    assertTrue(AnnotationReviewReason.AMBIGUOUS_PITCH_TABLE_IDENTITY in flag.reasons)
    assertTrue(AnnotationReviewReason.POSSIBLE_OCTAVE_TRACK_JUMP in flag.reasons)
    assertTrue(flag.evidence.any { detail -> "Pitch-table identities" in detail })
    assertTrue(flag.evidence.any { detail -> "acoustic F0" in detail })
  }

  @Test
  fun flagsAWeakContourGapAndPossibleSamePitchReattackInsideAnEvent() {
    val event = AnnotationNoteEvent(0L, 300L, note(0.8f))
    val contour =
      listOf(
        PitchContourPoint(25.0, 440f, 0.8f),
        PitchContourPoint(50.0, 440f, 0.8f),
        PitchContourPoint(75.0, null, 0f),
        PitchContourPoint(87.5, null, 0f),
        PitchContourPoint(100.0, null, 0f),
        PitchContourPoint(125.0, 440f, 0.8f),
        PitchContourPoint(150.0, 440f, 0.8f),
      )

    val flag = AnnotationReviewTriage.prioritize(listOf(event), contour).single()

    assertTrue(AnnotationReviewReason.VOICING_GAP_IN_NOTE in flag.reasons)
    assertTrue(AnnotationReviewReason.POSSIBLE_SAME_PITCH_REATTACK in flag.reasons)
  }

  @Test
  fun changedEventsBecomeCorrectedWhileUnchangedDecisionsSurviveEdits() {
    val confirmed = AnnotationNoteEvent(0L, 100L, note(0.8f), reviewDecision = AnnotationReviewDecision.CONFIRMED)
    val deferred = AnnotationNoteEvent(100L, 200L, note(0.8f), reviewDecision = AnnotationReviewDecision.DEFERRED)
    val changed = deferred.copy(endMs = 250L)

    val reviewed = markChangedEventsCorrected(listOf(confirmed, deferred), listOf(confirmed, changed))

    assertEquals(AnnotationReviewDecision.CONFIRMED, reviewed[0].reviewDecision)
    assertEquals(AnnotationReviewDecision.CORRECTED, reviewed[1].reviewDecision)
  }

  @Test
  fun pendingQueueFiltersReviewedFlagsButAllEventsRemainsNavigable() {
    val pending = AnnotationNoteEvent(0L, 100L, note(0.2f))
    val confirmed = pending.copy(startMs = 100L, endMs = 200L, reviewDecision = AnnotationReviewDecision.CONFIRMED)
    val unflagged = pending.copy(startMs = 200L, endMs = 300L, note = note(0.8f))
    val flags =
      listOf(
        AnnotationReviewFlag(0, 4, listOf(AnnotationReviewReason.LOW_DETECTOR_SUPPORT), listOf("weak")),
        AnnotationReviewFlag(1, 4, listOf(AnnotationReviewReason.LOW_DETECTOR_SUPPORT), listOf("weak")),
      )
    val notes = listOf(pending, confirmed, unflagged)

    assertEquals(listOf(0), annotationReviewQueueEventIndices(notes, flags, showAllEvents = false))
    assertEquals(listOf(0, 1, 2), annotationReviewQueueEventIndices(notes, flags, showAllEvents = true))
  }

  private fun note(support: Float): ShakuhachiNoteWithRegister =
    ShakuhachiNoteWithRegister(
      ShakuhachiNote.RO,
      ShakuhachiRegister.OTSU,
      1,
      transcriptionConfidence = support,
    )
}
