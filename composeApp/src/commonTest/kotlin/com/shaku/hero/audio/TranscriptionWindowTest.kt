package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TranscriptionWindowTest {
  @Test
  fun transcriptionTimingAndTailFrameCountAreStableAcrossSampleRates() {
    val sampleRates = listOf(8_000, 44_100, 48_000)
    val firstPitch = pitchFor(ShakuhachiNote.RO)
    val secondPitch = pitchFor(ShakuhachiNote.TSU)
    for (sampleRate in sampleRates) {
      val hopSize = (HOP_SIZE * sampleRate.toDouble() / SAMPLE_RATE).roundToInt()
      val sampleCount = sampleRate * 2 + hopSize / 3
      val detector =
        ScriptedPitchDetector(
          pitchAtFrame = { frame ->
            if (frame.toLong() * hopSize * 1_000L / sampleRate < 1_000L) firstPitch else secondPitch
          },
          confidenceAtFrame = { 0.9f },
        )

      val notes =
        FluteTranscriptionEngine(pitchDetector = detector).transcribe(
          FloatArray(sampleCount),
          sampleRate,
          FluteTranscriptionEngine.TranscriptionConfig(ShakuhachiLength.L_1_8, bpm = 120),
        )

      assertEquals(listOf(ShakuhachiNote.RO, ShakuhachiNote.TSU), notes.map { note -> note.note })
      assertTrue(
        kotlin.math.abs((notes.first().measuredDurationMs ?: 0L) - 1_000L) <= 60L,
        "First note timing changed at $sampleRate Hz: ${notes.first()}",
      )
      assertEquals(
        (sampleCount + hopSize - 1) / hopSize,
        detector.detectionCount,
        "Final partial analysis hops were not consumed at $sampleRate Hz",
      )
    }
  }

  @Test
  fun lowConfidenceDetectionMatchingPreviousPitchContinuesTheNote() {
    val length = ShakuhachiLength.L_1_8
    val previousPitch = pitchFor(ShakuhachiNote.RO)
    val detector =
      ScriptedPitchDetector(
        pitchAtFrame = { previousPitch },
        confidenceAtFrame = { frame -> if (frame in 5..9) 0.2f else 0.9f },
      )
    val frameCount = 15
    val samples = FloatArray(FRAME_SIZE + HOP_SIZE * (frameCount - 1))

    val notes =
      FluteTranscriptionEngine(pitchDetector = detector).transcribe(
        samples,
        SAMPLE_RATE,
        FluteTranscriptionEngine.TranscriptionConfig(length, bpm = 120),
      )

    assertEquals(listOf(ShakuhachiNote.RO), notes.map { note -> note.note })
  }

  @Test
  fun briefLowConfidenceDifferentPitchExcursionDoesNotSplitTheNote() {
    val length = ShakuhachiLength.L_1_8
    val previousPitch = pitchFor(ShakuhachiNote.RO)
    val differentPitch = pitchFor(ShakuhachiNote.TSU)
    val detector =
      ScriptedPitchDetector(
        pitchAtFrame = { frame -> if (frame in 5..9) differentPitch else previousPitch },
        confidenceAtFrame = { frame -> if (frame in 5..9) 0.2f else 0.9f },
      )
    val frameCount = 16
    val samples = FloatArray(FRAME_SIZE + HOP_SIZE * (frameCount - 1))

    val notes =
      FluteTranscriptionEngine(pitchDetector = detector).transcribe(
        samples,
        SAMPLE_RATE,
        FluteTranscriptionEngine.TranscriptionConfig(length, bpm = 120),
      )

    assertEquals(
      listOf(ShakuhachiNote.RO),
      notes.map { note -> note.note },
    )
  }

  @Test
  fun samePitchAttackInsideChangedPitchRunSplitsAtSourceClockOnset() {
    val firstPitch = pitchFor(ShakuhachiNote.RO)
    val secondPitch = pitchFor(ShakuhachiNote.TSU)

    fun transcribeWithDip(hasDip: Boolean) =
      FluteTranscriptionEngine(
        pitchDetector =
          ScriptedPitchDetector(
            pitchAtFrame = { frame -> if (frame < 10) firstPitch else secondPitch },
            confidenceAtFrame = { 0.9f },
          ),
        enableVolumeDynamics = false,
      ).transcribe(
        FloatArray(FRAME_SIZE + HOP_SIZE * 31) { sampleIndex ->
          val frame = sampleIndex / HOP_SIZE
          if (hasDip && frame in 18..19) 0.001f else 0.08f
        },
        SAMPLE_RATE,
        FluteTranscriptionEngine.TranscriptionConfig(ShakuhachiLength.L_1_8, bpm = 120),
      )

    val repeatedAttackNotes = transcribeWithDip(hasDip = true)
    assertEquals(
      listOf(ShakuhachiNote.RO, ShakuhachiNote.TSU, ShakuhachiNote.TSU),
      repeatedAttackNotes.map { note -> note.note },
    )
    assertEquals(listOf(128L, 85L, 160L), repeatedAttackNotes.map { note -> note.measuredDurationMs })

    val steadyNotes = transcribeWithDip(hasDip = false)
    assertEquals(listOf(ShakuhachiNote.RO, ShakuhachiNote.TSU), steadyNotes.map { note -> note.note })
    assertEquals(listOf(128L, 245L), steadyNotes.map { note -> note.measuredDurationMs })
  }

  @Test
  fun multiPassShortRampFragmentsKeepTheirEnvelopeAndMeasuredBounds() {
    val firstPitch = pitchFor(ShakuhachiNote.RO)
    val passingPitch = pitchFor(ShakuhachiNote.TSU)
    val durationMs = 850
    val sampleCount = SAMPLE_RATE * durationMs / 1_000
    val samples =
      FloatArray(sampleCount) { sampleIndex ->
        val elapsedMs = sampleIndex * 1_000.0 / SAMPLE_RATE
        val frequency =
          when {
            elapsedMs < 350.0 -> firstPitch
            elapsedMs < 500.0 -> passingPitch
            else -> firstPitch
          }
        val amplitude = 0.5 * (1.0 - 0.6 * sampleIndex / sampleCount)
        (amplitude * sin(2.0 * PI * frequency * sampleIndex / SAMPLE_RATE)).toFloat()
      }
    val notes =
      FluteTranscriptionEngine(
        pitchDetector =
          ScriptedPitchDetector(
            pitchAtFrame = { firstPitch },
            confidenceAtFrame = { 0.9f },
          ),
      ).transcribe(
        samples,
        SAMPLE_RATE,
        FluteTranscriptionEngine.TranscriptionConfig(ShakuhachiLength.L_1_8, bpm = 120, multiPass = true),
      )

    assertEquals(listOf(ShakuhachiNote.RO, ShakuhachiNote.TSU, ShakuhachiNote.RO), notes.map { note -> note.note })
    assertTrue(notes.first().noteDuration < 4 && notes.last().noteDuration < 4)
    assertTrue(notes.first().endVolume != null && notes.last().endVolume != null)
    assertTrue(notes.all { note -> note.volumeFadeCount == 0 && note.volumeCrescendoCount == 0 })
    assertTrue(kotlin.math.abs(notes.sumOf { note -> note.measuredDurationMs ?: 0L } - durationMs) <= 3L)
  }

  @Test
  fun prefersNonMeriPitchWhenBothCandidatesAreWithinPitchTolerance() {
    val ambiguousPitch = sqrt(pitchFor(ShakuhachiNote.RO) * pitchFor(ShakuhachiNote.RO_M))

    val notes = transcribeConstantPitch(ambiguousPitch)

    assertEquals(listOf(ShakuhachiNote.RO), notes.map { note -> note.note })
  }

  @Test
  fun keepsMeriWhenItIsClearlyCloserWithinTolerance() {
    val pitch = pitchFor(ShakuhachiNote.RO) * 2.0.pow(-75.0 / 1200.0).toFloat()

    val notes = transcribeConstantPitch(pitch)

    assertEquals(listOf(ShakuhachiNote.RO_M), notes.map { note -> note.note })
  }

  @Test
  fun keepsMeriPitchWhenTheNonMeriPitchIsOutsideTolerance() {
    val notes = transcribeConstantPitch(pitchFor(ShakuhachiNote.RO_M))

    assertEquals(listOf(ShakuhachiNote.RO_M), notes.map { note -> note.note })
  }

  @Test
  fun volumeEstimateUsesTheFullPitchAnalysisFrame() {
    val length = ShakuhachiLength.L_1_8
    val pitches = ShakuhachiPitchDatabase.getPitchesWithRegister(length)
    val firstPitch =
      pitches.first { pitch ->
        pitch.note == ShakuhachiNote.RO &&
          pitch.register == ShakuhachiRegister.OTSU
      }
    val secondPitch =
      pitches.first { pitch ->
        pitch.note == ShakuhachiNote.TSU &&
          pitch.register == ShakuhachiRegister.OTSU
      }
    val firstNoteSamples = SAMPLE_RATE
    val samples = FloatArray(firstNoteSamples * 2)
    for (sampleIndex in samples.indices) {
      val firstNote = sampleIndex < firstNoteSamples
      val frequency = if (firstNote) firstPitch.frequency else secondPitch.frequency
      val frameOffset = sampleIndex % FRAME_SIZE
      val amplitude = if (firstNote && frameOffset < HOP_SIZE) 0f else 0.5f
      samples[sampleIndex] = (amplitude * sin(2.0 * PI * frequency * sampleIndex / SAMPLE_RATE)).toFloat()
    }
    val detector =
      ScriptedPitchDetector(
        pitchAtFrame = { frame ->
          val frameCenter = frame * HOP_SIZE + FRAME_SIZE / 2
          if (frameCenter < firstNoteSamples) firstPitch.frequency else secondPitch.frequency
        },
        confidenceAtFrame = { 0.9f },
      )

    val notes =
      FluteTranscriptionEngine(pitchDetector = detector).transcribe(
        samples,
        SAMPLE_RATE,
        FluteTranscriptionEngine.TranscriptionConfig(length, bpm = 120),
      )

    assertEquals(listOf(ShakuhachiNote.RO, ShakuhachiNote.TSU), notes.map { note -> note.note })
    assertTrue(
      notes.first().volume > 0.82f,
      "Expected volume from the complete frame, got ${notes.first().volume}",
    )
  }

  @Test
  fun multiPassRecoveryAlignsFineEventsWithSourceClockAfterDifferentLeadInTrims() {
    val firstPitch = pitchFor(ShakuhachiNote.RO)
    val passingPitch = pitchFor(ShakuhachiNote.TSU)
    val sampleRate = SAMPLE_RATE
    val durationMs = 1_400
    val expectedPassingStartMs = 750L
    val expectedPassingEndMs = 900L
    val samples =
      FloatArray(sampleRate * durationMs / 1_000) { sampleIndex ->
        val elapsedMs = sampleIndex * 1_000.0 / sampleRate
        val frequency =
          when {
            elapsedMs < 250.0 -> null
            elapsedMs < expectedPassingStartMs -> firstPitch
            elapsedMs < expectedPassingEndMs -> passingPitch
            else -> firstPitch
          }
        frequency?.let { pitch ->
          val phase = 2.0 * PI * pitch * sampleIndex / sampleRate
          (0.35 * sin(phase) + 0.12 * sin(phase * 2.0)).toFloat()
        } ?: 0f
      }
    val session =
      FluteTranscriptionEngine(
        pitchDetector =
          ScriptedPitchDetector(
            pitchAtFrame = { frame ->
              val coarseFrameCenterMs = (frame * HOP_SIZE + FRAME_SIZE / 2) * 1_000.0 / SAMPLE_RATE
              if (coarseFrameCenterMs < 400.0) 0f else firstPitch
            },
            confidenceAtFrame = { 0.9f },
          ),
        enableVolumeDynamics = false,
      ).createSession(
        FluteTranscriptionEngine.TranscriptionConfig(ShakuhachiLength.L_1_8, bpm = 120, multiPass = true),
        sampleRate,
        totalDurationMs = durationMs.toLong(),
      )
    session.addSamples(samples)
    val notes = session.finish()
    assertTrue(session.leadingSilenceMs in 350L..420L, "Unexpected coarse-pass lead-in: ${session.leadingSilenceMs} ms")

    assertEquals(
      listOf(ShakuhachiNote.RO, ShakuhachiNote.TSU, ShakuhachiNote.RO),
      notes.map { note -> note.note },
    )
    val passingNoteIndex = notes.indexOfFirst { note -> note.note == ShakuhachiNote.TSU }
    val passingStartMs =
      session.leadingSilenceMs + notes.take(passingNoteIndex).sumOf { note -> note.measuredDurationMs ?: 0L }
    val passingEndMs = passingStartMs + (notes[passingNoteIndex].measuredDurationMs ?: 0L)
    assertTrue(
      kotlin.math.abs(passingStartMs - expectedPassingStartMs) <= 60L,
      "Recovered pitch started at $passingStartMs ms instead of $expectedPassingStartMs ms",
    )
    assertTrue(
      kotlin.math.abs(passingEndMs - expectedPassingEndMs) <= 60L,
      "Recovered pitch ended at $passingEndMs ms instead of $expectedPassingEndMs ms",
    )
    val outputEndMs = session.leadingSilenceMs + notes.sumOf { note -> note.measuredDurationMs ?: 0L }
    assertTrue(kotlin.math.abs(outputEndMs - durationMs) <= 3L, "Output duration changed to $outputEndMs ms")
  }

  private fun transcribeConstantPitch(pitch: Float) =
    FluteTranscriptionEngine(
      pitchDetector =
        ScriptedPitchDetector(
          pitchAtFrame = { pitch },
          confidenceAtFrame = { 0.9f },
        ),
    ).transcribe(
      FloatArray(FRAME_SIZE + HOP_SIZE * 14),
      SAMPLE_RATE,
      FluteTranscriptionEngine.TranscriptionConfig(ShakuhachiLength.L_1_8, bpm = 120),
    )

  private fun pitchFor(note: ShakuhachiNote): Float =
    ShakuhachiPitchDatabase
      .getPitchesWithRegister(ShakuhachiLength.L_1_8)
      .first { pitch -> pitch.note == note && pitch.register == ShakuhachiRegister.OTSU }
      .frequency

  private class ScriptedPitchDetector(
    private val pitchAtFrame: (Int) -> Float,
    private val confidenceAtFrame: (Int) -> Float,
  ) : PitchDetector {
    private var frame = 0
    val detectionCount: Int
      get() = frame

    override fun detectPitch(
      samples: FloatArray,
      sampleRate: Int,
    ): PitchDetector.PitchResult {
      val result =
        PitchDetector.PitchResult(
          pitch = pitchAtFrame(frame),
          confidence = confidenceAtFrame(frame),
          timestamp = 0L,
        )
      frame++
      return result
    }

    override fun reset() {
      frame = 0
    }
  }

  private companion object {
    const val SAMPLE_RATE = 48_000
    const val FRAME_SIZE = 2048
    const val HOP_SIZE = 512
  }
}
