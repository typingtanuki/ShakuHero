package com.shaku.hero.viewmodel

import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals

class AnnotationReportFormatterTest {
  @Test
  fun reportIncludesCurrentEventTimingsPitchesRestsAndWrittenDurations() {
    val events =
      listOf(
        AnnotationNoteEvent(
          startMs = 0L,
          endMs = 500L,
          note =
            ShakuhachiNoteWithRegister(
              note = ShakuhachiNote.RO,
              register = ShakuhachiRegister.OTSU,
              noteDuration = 2,
              measuredDurationMs = 500L,
            ),
        ),
        AnnotationNoteEvent(startMs = 500L, endMs = 1_000L, note = null),
      )

    val report = AnnotationReportFormatter.format("Test song", ShakuhachiLength.L_1_8, 180, 0.21f, 100, events)

    assertEquals(
      """Song: Test song
Shakuhachi length: 1.8 shaku
Source audio BPM: 180 BPM
Source tempo confidence: 21%
Generated song BPM: 100 BPM
Events: 2

Index | Start | End | Duration | Note | Written sixteenths
01 | 0.000 s | 0.500 s | 500ms | OTSU RO | 2
02 | 0.500 s | 1.000 s | 500ms | REST | —
""",
      report,
    )
  }
}
