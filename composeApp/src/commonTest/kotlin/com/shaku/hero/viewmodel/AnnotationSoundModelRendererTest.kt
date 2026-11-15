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
    val progress = mutableListOf<Float>()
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
        onProgress = { value -> progress.add(value) },
      )

    assertEquals(2, rows.size)
    assertEquals(listOf(0.5f, 1f), progress)
    val boundaryStart = (rows[0].frameCount - 2) * rows[0].frequencyBandCount
    assertTrue(rows[0].magnitudes.take(boundaryStart).all { magnitude -> magnitude.toInt() == 0 })
    assertTrue(rows[0].magnitudes.drop(boundaryStart).any { magnitude -> (magnitude.toInt() and 0xff) > 0 })
    assertTrue(rows[1].magnitudes.any { magnitude -> (magnitude.toInt() and 0xff) > 0 })
  }

  @Test
  fun preservesTheSpectrumAcrossRenderedRowBoundaries() {
    val pitchTable = ShakuhachiPitchDatabase.getPitchesWithRegister(ShakuhachiLength.L_1_8)
    val pitch = pitchTable.first { candidate -> candidate.note == ShakuhachiNote.RO && candidate.register == ShakuhachiRegister.OTSU }
    val note =
      ShakuhachiNoteWithRegister(
        note = pitch.note,
        register = pitch.register,
        noteDuration = 8,
        measuredDurationMs = 2_000L,
      )
    val rows =
      AnnotationSoundModelRenderer.renderRows(
        events = listOf(AnnotationNoteEvent(0L, 2_000L, note)),
        pitches = pitchTable,
        durationMs = 2_000L,
        rowDurationMs = 1_000L,
      )
    val firstRow = rows.first()
    val previousFrameStart = (firstRow.frameCount - 2) * firstRow.frequencyBandCount
    val finalFrameStart = (firstRow.frameCount - 1) * firstRow.frequencyBandCount
    val largestBandDifference =
      (0 until firstRow.frequencyBandCount).maxOf { band ->
        val previous = firstRow.magnitudes[previousFrameStart + band].toInt() and 0xff
        val final = firstRow.magnitudes[finalFrameStart + band].toInt() and 0xff
        kotlin.math.abs(previous - final)
      }

    assertTrue(largestBandDifference <= 20, "The row-edge spectrum differs from the preceding steady note: $largestBandDifference")
  }
}
