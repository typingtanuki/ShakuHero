package com.shaku.hero.data

import com.shaku.hero.audio.AcousticPitchEstimate
import com.shaku.hero.audio.PitchContourPoint
import com.shaku.hero.audio.PitchIdentityAlternative
import com.shaku.hero.audio.TranscriptionLengthMode
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JvmAnnotationDraftStorageTest {
  @Test
  fun keepsPrivateAudioAndReviewedEvidenceAcrossStorageRecreation() {
    val root = Files.createTempDirectory("shaku-audio-draft").toFile()
    try {
      val source = root.resolve("recording.wav")
      val sourceBytes = "private local audio".encodeToByteArray()
      source.writeBytes(sourceBytes)
      val storage = JvmAnnotationDraftStorage(root.resolve("drafts"))
      val copiedSource = storage.copyRecording(source.absolutePath, "recording.wav")
      assertEquals(
        "757e2aada559b2a6f6658fc4badf370b524c0e089b4b8b2b916511b0a9497bef",
        copiedSource.sourceFingerprint,
      )
      val note = ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 3, measuredDurationMs = 187L)
      val event =
        AnnotationDraftEvent(
          startMs = 120L,
          endMs = 307L,
          note = note,
          acousticPitchEstimate =
            AcousticPitchEstimate(
              medianFrequencyHz = 440f,
              pitchTableAlternatives =
                listOf(PitchIdentityAlternative(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 440f, 0f)),
            ),
          reviewDecision = AnnotationReviewDecision.DEFERRED,
        )
      val draft =
        AudioAnnotationDraft(
          id = copiedSource.id,
          title = copiedSource.title,
          audioPath = copiedSource.audioPath,
          sourceFingerprint = copiedSource.sourceFingerprint,
          durationMs = 1_000L,
          leadingSilenceMs = 120L,
          generatedSongBpm = 100,
          length = ShakuhachiLength.L_1_8,
          generatedEvents = listOf(event),
          reviewedEvents = listOf(event.copy(startMs = 125L)),
          pitchContour = listOf(PitchContourPoint(130.0, 440f, 0.8f)),
          updatedAtEpochMs = 0L,
          sourceAudioBpm = 180,
          sourceTempoConfidence = 0.21f,
          preferredLength = ShakuhachiLength.L_1_6,
          lengthSelectionMode = TranscriptionLengthMode.AUTOMATIC,
          resolvedLength = ShakuhachiLength.L_2_4,
          lengthCandidates = listOf(ShakuhachiLength.L_1_6, ShakuhachiLength.L_1_8),
          lengthIsAmbiguous = true,
        )

      storage.save(draft)

      val restartedStorage = JvmAnnotationDraftStorage(root.resolve("drafts"))
      val restored = checkNotNull(restartedStorage.load(copiedSource.id))
      assertEquals(
        sourceBytes.toList(),
        File(restored.audioPath)
          .readBytes()
          .toList(),
      )
      assertEquals(copiedSource.sourceFingerprint, restored.sourceFingerprint)
      assertEquals(draft.generatedEvents, restored.generatedEvents)
      assertEquals(draft.reviewedEvents, restored.reviewedEvents)
      assertEquals(draft.pitchContour, restored.pitchContour)
      assertTrue(restored.updatedAtEpochMs > 0L)
      assertEquals(draft.preferredLength, restored.preferredLength)
      assertEquals(draft.lengthSelectionMode, restored.lengthSelectionMode)
      assertEquals(draft.resolvedLength, restored.resolvedLength)
      assertEquals(draft.lengthCandidates, restored.lengthCandidates)
      assertEquals(draft.lengthIsAmbiguous, restored.lengthIsAmbiguous)
      assertEquals(restored, restartedStorage.loadLatest())
    } finally {
      root.deleteRecursively()
    }
  }
}
