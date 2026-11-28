package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister

internal data class ReviewedEvent(
  val startMs: Long,
  val endMs: Long,
  val note: ShakuhachiNote,
  val register: ShakuhachiRegister = ShakuhachiRegister.OTSU,
)

internal data class HumanReviewedAudioReference(
  val reviewNumber: Int,
  val events: List<ReviewedEvent>,
  val mergedSamePitchBoundaryMs: Set<Long> = emptySet(),
  val cleanupMode: TranscriptionCleanupMode? = null,
) {
  fun eventsForBenchmark(): List<ReviewedEvent> {
    if (mergedSamePitchBoundaryMs.isEmpty()) return events
    val result = ArrayList<ReviewedEvent>(events.size)
    events.forEach { event ->
      val previous = result.lastOrNull()
      if (
        event.startMs in mergedSamePitchBoundaryMs &&
        previous?.endMs == event.startMs &&
        previous.note == event.note &&
        previous.register == event.register
      ) {
        result[result.lastIndex] = previous.copy(endMs = event.endMs)
      } else {
        result.add(event)
      }
    }
    return result
  }
}

internal object AnnotationReviewHumanReferenceData {
  val review11 =
    listOf(
      ReviewedEvent(0L, 803L, ShakuhachiNote.RO),
      ReviewedEvent(803L, 3_915L, ShakuhachiNote.RO_M),
      ReviewedEvent(3_915L, 7_543L, ShakuhachiNote.REST),
      ReviewedEvent(7_543L, 9_950L, ShakuhachiNote.RO_M),
      ReviewedEvent(9_950L, 10_449L, ShakuhachiNote.RO),
      ReviewedEvent(10_449L, 10_698L, ShakuhachiNote.RO_M),
      ReviewedEvent(10_698L, 10_948L, ShakuhachiNote.RO),
      ReviewedEvent(10_948L, 14_000L, ShakuhachiNote.RO_M),
    )

  val review12 =
    listOf(
      ReviewedEvent(0L, 232L, ShakuhachiNote.CHI),
      ReviewedEvent(232L, 4_005L, ShakuhachiNote.RI_M),
      ReviewedEvent(4_005L, 4_713L, ShakuhachiNote.REST),
      ReviewedEvent(4_713L, 5_965L, ShakuhachiNote.RI_M, ShakuhachiRegister.KAN),
      ReviewedEvent(5_965L, 6_419L, ShakuhachiNote.CHI),
      ReviewedEvent(6_419L, 6_640L, ShakuhachiNote.RI_M, ShakuhachiRegister.KAN),
      ReviewedEvent(6_640L, 8_208L, ShakuhachiNote.RE_M, ShakuhachiRegister.KAN),
      ReviewedEvent(8_208L, 8_649L, ShakuhachiNote.REST),
      ReviewedEvent(8_649L, 10_274L, ShakuhachiNote.TSU_M, ShakuhachiRegister.KAN),
      ReviewedEvent(10_274L, 10_507L, ShakuhachiNote.RO, ShakuhachiRegister.KAN),
      ReviewedEvent(10_507L, 12_573L, ShakuhachiNote.RE_M, ShakuhachiRegister.KAN),
      ReviewedEvent(12_573L, 13_003L, ShakuhachiNote.REST),
      ReviewedEvent(13_003L, 14_000L, ShakuhachiNote.HI),
    )

  val review13 =
    listOf(
      ReviewedEvent(0L, 2_016L, ShakuhachiNote.REST),
      ReviewedEvent(2_016L, 3_058L, ShakuhachiNote.RO_M),
      ReviewedEvent(3_058L, 3_224L, ShakuhachiNote.RO_M),
      ReviewedEvent(3_224L, 4_425L, ShakuhachiNote.RE),
      ReviewedEvent(4_425L, 6_733L, ShakuhachiNote.RE),
      ReviewedEvent(6_733L, 7_999L, ShakuhachiNote.RI_DM),
      ReviewedEvent(7_999L, 8_138L, ShakuhachiNote.RI_M),
      ReviewedEvent(8_138L, 8_960L, ShakuhachiNote.RI_DM),
      ReviewedEvent(8_960L, 11_470L, ShakuhachiNote.TSU_DM),
      ReviewedEvent(11_470L, 12_236L, ShakuhachiNote.RO),
      ReviewedEvent(12_236L, 12_481L, ShakuhachiNote.RO),
      ReviewedEvent(12_481L, 13_119L, ShakuhachiNote.RO),
      ReviewedEvent(13_119L, 13_281L, ShakuhachiNote.RO_M),
      ReviewedEvent(13_281L, 14_000L, ShakuhachiNote.RO),
    )

  val review14 =
    listOf(
      ReviewedEvent(0L, 2_275L, ShakuhachiNote.REST),
      ReviewedEvent(2_275L, 3_401L, ShakuhachiNote.RO),
      ReviewedEvent(3_401L, 4_086L, ShakuhachiNote.TSU),
      ReviewedEvent(4_086L, 4_760L, ShakuhachiNote.RE),
      ReviewedEvent(4_760L, 5_433L, ShakuhachiNote.CHI),
      ReviewedEvent(5_433L, 6_357L, ShakuhachiNote.RI),
      ReviewedEvent(6_357L, 6_400L, ShakuhachiNote.REST),
    )

  val review15 =
    listOf(
      ReviewedEvent(0L, 255L, ShakuhachiNote.REST),
      ReviewedEvent(255L, 1_056L, ShakuhachiNote.RE),
      ReviewedEvent(1_056L, 1_137L, ShakuhachiNote.CHI_M),
      ReviewedEvent(1_137L, 1_845L, ShakuhachiNote.RE),
      ReviewedEvent(1_845L, 2_612L, ShakuhachiNote.RI),
      ReviewedEvent(2_612L, 3_227L, ShakuhachiNote.HI),
      ReviewedEvent(3_227L, 4_179L, ShakuhachiNote.TSU_DM, ShakuhachiRegister.KAN),
      ReviewedEvent(4_179L, 5_073L, ShakuhachiNote.HI),
      ReviewedEvent(5_073L, 6_455L, ShakuhachiNote.RI),
      ReviewedEvent(6_455L, 6_745L, ShakuhachiNote.REST),
      ReviewedEvent(6_745L, 7_546L, ShakuhachiNote.CHI_M),
      ReviewedEvent(7_546L, 8_510L, ShakuhachiNote.TSU),
      ReviewedEvent(8_510L, 9_224L, ShakuhachiNote.RE),
      ReviewedEvent(9_224L, 9_938L, ShakuhachiNote.RE),
      ReviewedEvent(9_938L, 12_573L, ShakuhachiNote.RI),
      ReviewedEvent(12_573L, 14_000L, ShakuhachiNote.REST),
    )

  val benchmarkReferences =
    listOf(
      HumanReviewedAudioReference(11, review11),
      HumanReviewedAudioReference(12, review12, cleanupMode = TranscriptionCleanupMode.AGGRESSIVE),
      HumanReviewedAudioReference(13, review13),
      HumanReviewedAudioReference(14, review14),
      // The user prefers missing this unsupported re-attack over emitting a ghost note.
      HumanReviewedAudioReference(15, review15, mergedSamePitchBoundaryMs = setOf(9_224L)),
    )
}
