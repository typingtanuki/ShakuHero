package com.shaku.hero.viewmodel

import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class AnnotationTextCodecTest {
  @Test
  fun roundTripPreservesMillisecondBoundsAndNotation() {
    val events =
      listOf(
        AnnotationNoteEvent(0L, 1_234L, null),
        AnnotationNoteEvent(
          1_234L,
          1_999L,
          ShakuhachiNoteWithRegister(
            note = ShakuhachiNote.RO,
            register = ShakuhachiRegister.KAN,
            noteDuration = 3,
            measuredDurationMs = 765L,
          ),
        ),
      )

    val sourceFingerprint = "a".repeat(64)
    val text =
      AnnotationTextCodec.format(
        "test-song",
        ShakuhachiLength.L_1_8,
        10_001L,
        events,
        "local-audio;sha256=$sourceFingerprint;review=unverified",
      )
    val restored = AnnotationTextCodec.parse(text)

    assertEquals("test-song", restored.songId)
    assertEquals(ShakuhachiLength.L_1_8, restored.shakuhachiLength)
    assertEquals(10_001L, restored.durationMs)
    assertEquals(events, restored.events)
    assertEquals(sourceFingerprint, restored.sourceFingerprint)
  }

  @Test
  fun rejectsOverlappingEventsAndOutOfRangeTiming() {
    val valid =
      AnnotationTextCodec.format(
        "test-song",
        ShakuhachiLength.L_1_8,
        2_000L,
        listOf(
          AnnotationNoteEvent(0L, 1_000L, null),
          AnnotationNoteEvent(
            1_000L,
            1_500L,
            ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 2),
          ),
        ),
      )

    assertFailsWith<IllegalArgumentException> {
      AnnotationTextCodec.parse(valid.replace("event\t1000\t1500", "event\t900\t1500"))
    }
    assertFailsWith<IllegalStateException> {
      AnnotationTextCodec.parse(valid.replace("event\t1000\t1500", "event\t1000\t2500"))
    }
  }
}
