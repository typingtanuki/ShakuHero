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
  fun rendersAnExplicitEndpointForShortNoteSegments() {
    val pitchTable = ShakuhachiPitchDatabase.getPitchesWithRegister(ShakuhachiLength.L_1_8)
    val pitch = pitchTable.first { candidate -> candidate.note == ShakuhachiNote.RO && candidate.register == ShakuhachiRegister.OTSU }
    val note =
      ShakuhachiNoteWithRegister(
        note = pitch.note,
        register = pitch.register,
        noteDuration = 2,
        measuredDurationMs = 1_000L,
        endVolume = 0.5f,
      )
    val rampedRows =
      AnnotationSoundModelRenderer
        .renderRows(
          events = listOf(AnnotationNoteEvent(0L, 1_000L, note)),
          pitches = pitchTable,
          durationMs = 1_000L,
          rowDurationMs = 1_000L,
        )
    val steadyNote = note.copy(endVolume = null)
    val steadyRows =
      AnnotationSoundModelRenderer
        .renderRows(
          events = listOf(AnnotationNoteEvent(0L, 1_000L, steadyNote)),
          pitches = pitchTable,
          durationMs = 1_000L,
          rowDurationMs = 1_000L,
        )
    val rampedRow = rampedRows.single()
    val steadyRow = steadyRows.single()
    val comparisonFrameIndex = rampedRow.frameCount * 2 / 3
    val rampedFrameStart = comparisonFrameIndex * rampedRow.frequencyBandCount
    val rampedFrameEnergy =
      (0 until rampedRow.frequencyBandCount).sumOf { band ->
        rampedRow.magnitudes[rampedFrameStart + band].toInt() and 0xff
      }
    val steadyFrameStart = comparisonFrameIndex * steadyRow.frequencyBandCount
    val steadyFrameEnergy =
      (0 until steadyRow.frequencyBandCount).sumOf { band ->
        steadyRow.magnitudes[steadyFrameStart + band].toInt() and 0xff
      }

    assertTrue(rampedFrameEnergy < steadyFrameEnergy, "ramped=$rampedFrameEnergy, steady=$steadyFrameEnergy")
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

  @Test
  fun rendersBentRampedRepeatAcrossDisplayTileBoundary() {
    val pitchTable = ShakuhachiPitchDatabase.getPitchesWithRegister(ShakuhachiLength.L_1_8)
    val pitch = pitchTable.first { candidate -> candidate.note == ShakuhachiNote.RO && candidate.register == ShakuhachiRegister.OTSU }
    val firstNote =
      ShakuhachiNoteWithRegister(
        note = pitch.note,
        register = pitch.register,
        noteDuration = 4,
        measuredDurationMs = 900L,
        volume = 0.8f,
      )
    val repeatedNote =
      firstNote.copy(
        measuredDurationMs = 600L,
        pitchBend = 3f,
        repeatArticulation = true,
        endVolume = 0.2f,
      )
    val events =
      listOf(
        AnnotationNoteEvent(0L, 900L, firstNote),
        AnnotationNoteEvent(900L, 1_500L, repeatedNote),
      )
    val repeatedRender =
      AnnotationSoundModelRenderer.renderRowsCached(
        events = events,
        pitches = pitchTable,
        durationMs = 2_000L,
        rowDurationMs = 1_000L,
      )
    val repeatedRows = repeatedRender.rows

    assertEquals(2, repeatedRows.size)
    assertTrue(
      dominantBand(repeatedRows[1], 1) >= dominantBand(repeatedRows[0], 5) + 2,
      "The second tile should show the bent fundamental after the boundary.",
    )
    assertTrue(
      frameEnergy(repeatedRows[1], 3) < frameEnergy(repeatedRows[1], 1),
      "The volume ramp should remain visible after the tile boundary.",
    )
    assertTrue(
      repeatedRender.timeline[1].repeatArticulation,
      "The repeated articulation remains in the tile-crossing event plan; its 8 ms dip is below the 4,096-sample spectrogram resolution.",
    )
  }

  @Test
  fun localTimelineEditsReuseUnaffectedRenderedTiles() {
    val pitchTable = ShakuhachiPitchDatabase.getPitchesWithRegister(ShakuhachiLength.L_1_8)
    val pitch = pitchTable.first { candidate -> candidate.note == ShakuhachiNote.RO && candidate.register == ShakuhachiRegister.OTSU }
    val note =
      ShakuhachiNoteWithRegister(
        note = pitch.note,
        register = pitch.register,
        noteDuration = 2,
        measuredDurationMs = 300L,
      )
    val events =
      listOf(
        AnnotationNoteEvent(0L, 800L, note),
        AnnotationNoteEvent(1_500L, 1_800L, note),
        AnnotationNoteEvent(2_000L, 2_500L, note),
      )
    val original =
      AnnotationSoundModelRenderer.renderRowsCached(
        events = events,
        pitches = pitchTable,
        durationMs = 4_000L,
        rowDurationMs = 1_000L,
      )
    val editedEvents =
      events.mapIndexed { index, event ->
        if (index == 1) event.copy(note = note.copy(pitchBend = 2f)) else event
      }
    val edited =
      AnnotationSoundModelRenderer.renderRowsCached(
        events = editedEvents,
        pitches = pitchTable,
        durationMs = 4_000L,
        rowDurationMs = 1_000L,
        previous = original,
      )

    assertTrue(edited.rows[0] === original.rows[0], "The earlier unaffected tile should be reused.")
    assertTrue(edited.rows[1] !== original.rows[1], "The edited tile should be regenerated.")
    assertTrue(edited.rows[2] !== original.rows[2], "The following tile should include the changed pitch transition.")
    assertTrue(edited.rows[3] === original.rows[3], "Tiles after the changed pitch state should be reused.")
  }

  private fun frameEnergy(
    spectrogram: com.shaku.hero.audio.SpectrogramData,
    frameIndex: Int,
  ): Int {
    val frameStart = frameIndex * spectrogram.frequencyBandCount
    return (0 until spectrogram.frequencyBandCount).sumOf { band ->
      spectrogram.magnitudes[frameStart + band].toInt() and 0xff
    }
  }

  private fun dominantBand(
    spectrogram: com.shaku.hero.audio.SpectrogramData,
    frameIndex: Int,
  ): Int {
    val frameStart = frameIndex * spectrogram.frequencyBandCount
    return (0 until spectrogram.frequencyBandCount).maxBy { band ->
      spectrogram.magnitudes[frameStart + band].toInt() and 0xff
    }
  }
}
