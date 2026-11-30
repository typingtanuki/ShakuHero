package com.shaku.hero.viewmodel

import com.shaku.hero.audio.AcousticPitchEstimate
import com.shaku.hero.audio.PitchContourPoint
import com.shaku.hero.audio.PitchIdentityAlternative
import com.shaku.hero.data.AnnotationDraftEvent
import com.shaku.hero.data.AnnotationReviewDecision
import com.shaku.hero.data.AudioChannelSelection
import com.shaku.hero.data.NoteExpressionPoint
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AnnotationReviewBackupCodecTest {
  @Test
  fun roundTripPreservesFullReviewAndSourceProvenance() {
    val note =
      ShakuhachiNoteWithRegister(
        note = ShakuhachiNote.RO,
        register = ShakuhachiRegister.KAN,
        noteDuration = 4,
        vibrato = 0.42f,
        volume = 0.6f,
        volumeFadeCount = 1,
        expressionCurve = listOf(NoteExpressionPoint(positionInSixteenths = 0.25, vibrato = 0.2f, expression = 0.8f)),
        measuredDurationMs = 280L,
        transcriptionConfidence = 0.91f,
      )
    val acousticEvidence =
      AcousticPitchEstimate(
        medianFrequencyHz = 293.66f,
        pitchTableAlternatives =
          listOf(
            PitchIdentityAlternative(
              note = ShakuhachiNote.RO,
              register = ShakuhachiRegister.KAN,
              referenceFrequencyHz = 293.66f,
              centsFromMedian = 1.2f,
            ),
          ),
      )
    val backup =
      AnnotationReviewBackup(
        version = 1,
        sourceFingerprint = "a".repeat(64),
        durationMs = 1_000L,
        leadingSilenceMs = 80L,
        generatedSongBpm = 96,
        length = ShakuhachiLength.L_1_8,
        generatedEvents = listOf(AnnotationDraftEvent(100L, 400L, note, acousticEvidence)),
        reviewedEvents =
          listOf(
            AnnotationDraftEvent(
              120L,
              420L,
              note.copy(volume = 0.75f, volumeFadeCount = 0, volumeCrescendoCount = 2, dynamicSwell = true),
              acousticEvidence,
              AnnotationReviewDecision.CORRECTED,
            ),
          ),
        pitchContour = listOf(PitchContourPoint(120.0, 293.66f, 0.88f)),
        sourceAudioBpm = 92,
        sourceTempoConfidence = 0.72f,
        audioChannelSelection = AudioChannelSelection.RIGHT,
      )

    val text = AnnotationReviewBackupCodec.format(backup)

    assertTrue(text.startsWith("SHAKU_REVIEW_BACKUP\t1\n"))
    assertEquals(backup, AnnotationReviewBackupCodec.parse(text))
    val legacyText =
      AnnotationReviewBackupCodec
        .format(backup.copy(audioChannelSelection = AudioChannelSelection.MIX))
        .replace(",\"audioChannelSelection\":\"MIX\"", "")
    assertEquals(AudioChannelSelection.MIX, AnnotationReviewBackupCodec.parse(legacyText).audioChannelSelection)
  }

  @Test
  fun rejectsUnsupportedVersionsAndInvalidEventBounds() {
    val backup =
      AnnotationReviewBackup(
        version = 1,
        sourceFingerprint = "a".repeat(64),
        durationMs = 1_000L,
        leadingSilenceMs = 0L,
        generatedSongBpm = 80,
        length = ShakuhachiLength.L_1_8,
        generatedEvents = emptyList(),
        reviewedEvents = listOf(AnnotationDraftEvent(100L, 200L, null)),
        pitchContour = emptyList(),
        sourceAudioBpm = null,
        sourceTempoConfidence = null,
      )
    val text = AnnotationReviewBackupCodec.format(backup)

    assertFailsWith<IllegalArgumentException> {
      AnnotationReviewBackupCodec.parse(text.replace("SHAKU_REVIEW_BACKUP\t1", "SHAKU_REVIEW_BACKUP\t2"))
    }
    assertFailsWith<IllegalArgumentException> {
      AnnotationReviewBackupCodec.format(
        backup.copy(reviewedEvents = listOf(AnnotationDraftEvent(100L, 1_001L, null))),
      )
    }
  }
}
