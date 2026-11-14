package com.shaku.hero.viewmodel

import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AnnotationSoundModelRendererTest {
  @Test
  fun rendersEachRowInRecordingTimeAndKeepsLeadingRestSilent() {
    val pitchTable = ShakuhachiPitchDatabase.getPitchesWithRegister(ShakuhachiLength.L_1_8)
    val pitch = pitchTable.first { candidate -> candidate.note == ShakuhachiNote.RO && candidate.register == ShakuhachiRegister.OTSU }
    val note =
      ShakuhachiNoteWithRegister(
        note = pitch.note,
        register = pitch.register,
        noteDuration = 4,
        measuredDurationMs = 1_000L,
      )
    val rows =
      AnnotationSoundModelRenderer.renderRows(
        events =
          listOf(
            AnnotationNoteEvent(0L, 1_000L, null),
            AnnotationNoteEvent(1_000L, 2_000L, note),
          ),
        pitches = pitchTable,
        durationMs = 2_000L,
        rowDurationMs = 1_000L,
      )

    assertEquals(2, rows.size)
    assertTrue(rows[0].magnitudes.all { magnitude -> magnitude.toInt() == 0 })
    assertTrue(rows[1].magnitudes.any { magnitude -> (magnitude.toInt() and 0xff) > 0 })
  }
}
