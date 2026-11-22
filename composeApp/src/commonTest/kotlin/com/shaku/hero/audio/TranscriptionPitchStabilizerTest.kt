package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class TranscriptionPitchStabilizerTest {
  private val sampleRate = 48_000
  private val hop = 480
  private val pitches = ShakuhachiPitchDatabase.getPitchesWithRegister(ShakuhachiLength.L_1_8)
  private val lower = pitches.first { it.note == ShakuhachiNote.RI_DM && it.register == ShakuhachiRegister.OTSU }
  private val upper = pitches.first { it.note == ShakuhachiNote.RI_M && it.register == ShakuhachiRegister.OTSU }
  private val boundary = sqrt(lower.frequency.toDouble() * upper.frequency)

  @Test
  fun boundaryCenteredSlowVibratoProducesOneSustainedConsumerEvent() {
    val frames = frames(180) { index -> shifted(boundary, 55.0 * sin(2.0 * PI * index / 40.0)) }
    val rawPitches = frames.map { it.selected.pitchHz }

    val mask = TranscriptionPitchStabilizer.stabilize(frames, sampleRate, 0.001f)
    val notes = consume(frames)

    assertEquals(1, notes.size, "Quantizer-boundary modulation became separate meri events: $notes")
    assertTrue(abs(notes.single().measuredDurationMs!! - 1_800L) <= 20L)
    assertTrue(mask.count { it } > 150)
    assertFalse(mask.first())
    assertTrue(rawPitches.distinct().size > 10)
    assertEquals(1, frames.map { it.selected.pitchHz }.distinct().size)
  }

  @Test
  fun asymmetricModulationSurvivesBriefSupportedDropoutsAndBadRecoveredPeriods() {
    val frames =
      frames(180) { index ->
        val phase = (index % 40) / 40.0
        val excursion = if (phase < 0.25) -55.0 + phase * 440.0 else 55.0 - (phase - 0.25) * 146.66666666666666
        shifted(boundary, excursion + 7.0)
      }.toMutableList()
    for (index in 61..73) {
      val frame = frames[index]
      val spurious = PyinPitchDetector.Candidate(shifted(boundary, 350.0), 0.1f, 0.02f)
      frames[index] = frame.copy(candidates = listOf(spurious), selected = spurious)
    }
    for (index in 110..111) {
      val frame = frames[index]
      val unvoiced = PyinPitchDetector.Candidate(null, 0.1f)
      frames[index] = frame.copy(candidates = frame.candidates + unvoiced, selected = unvoiced)
    }
    val candidates = frames.map { it.candidates }
    val evidence = frames.map { frame -> frame.candidates.map { it.periodicityEvidence } }

    val mask = TranscriptionPitchStabilizer.stabilize(frames, sampleRate, 0.001f)

    assertEquals(1, consume(frames).size)
    assertEquals(1, frames.map { it.selected.pitchHz }.distinct().size)
    assertTrue((61..73).all { mask[it] })
    assertTrue((110..111).all { mask[it] })
    for (index in frames.indices) assertSame(candidates[index], frames[index].candidates)
    assertEquals(evidence, frames.map { frame -> frame.candidates.map { it.periodicityEvidence } })
  }

  @Test
  fun nearbySemitoneChangesAndAnEightyMillisecondGraceKeepTheirDurations() {
    val frames = frames(100) { index -> if (index in 40..47) upper.frequency else lower.frequency }
    val selected = frames.map { it.selected }

    val mask = TranscriptionPitchStabilizer.stabilize(frames, sampleRate, 0.001f)
    val notes = consume(frames)

    assertEquals(listOf(lower.note, upper.note, lower.note), notes.map { it.note })
    assertEquals(listOf(400L, 80L, 520L), notes.map { it.measuredDurationMs })
    assertEquals(selected, frames.map { it.selected })
    assertFalse(mask.any { it })
  }

  @Test
  fun aSmoothSemitoneTransitionBetweenHeldNotesIsNotModulation() {
    val interval = 1_200.0 * kotlin.math.ln(upper.frequency / lower.frequency.toDouble()) / kotlin.math.ln(2.0)
    val frames =
      frames(100) { index ->
        when {
          index < 30 -> lower.frequency
          index < 46 -> shifted(lower.frequency.toDouble(), interval * (index - 30) / 16.0)
          else -> upper.frequency
        }
      }
    val selected = frames.map { it.selected }

    val mask = TranscriptionPitchStabilizer.stabilize(frames, sampleRate, 0.001f)
    val notes = consume(frames)

    assertEquals(selected, frames.map { it.selected })
    assertFalse(mask.any { it })
    assertEquals(lower.note, notes.first().note)
    assertEquals(upper.note, notes.last().note)
    assertTrue(notes.first().measuredDurationMs!! >= 300L)
    assertTrue(notes.last().measuredDurationMs!! >= 500L)
  }

  @Test
  fun repeatedHeldSemitonesAreNotMistakenForPeriodicModulation() {
    val interval = 1_200.0 * kotlin.math.ln(upper.frequency / lower.frequency.toDouble()) / kotlin.math.ln(2.0)
    val frames =
      frames(160) { index ->
        val block = index / 20
        val position = index % 20
        val from = if (block % 2 == 0) 0.0 else interval
        val to = if (block % 2 == 0) interval else 0.0
        val cents = if (position < 17 || block == 7) from else from + (to - from) * (position - 17) / 3.0
        shifted(lower.frequency.toDouble(), cents)
      }
    val selected = frames.map { it.selected }

    val mask = TranscriptionPitchStabilizer.stabilize(frames, sampleRate, 0.001f)
    val notes = consume(frames)

    assertEquals(selected, frames.map { it.selected })
    assertFalse(mask.any { it })
    assertEquals(List(8) { if (it % 2 == 0) lower.note else upper.note }, notes.map { it.note })
    assertEquals(1_600L, notes.sumOf { it.measuredDurationMs!! })
  }

  @Test
  fun repeatedAttacksInsideModulatedPitchRemainSeparateConsumerEvents() {
    val frames =
      frames(160) { index -> shifted(boundary, 45.0 * sin(2.0 * PI * index / 30.0)) }
        .mapIndexed { index, frame -> frame.copy(signalRms = if (index in 77..79) 0.004f else 0.08f) }

    val mask = TranscriptionPitchStabilizer.stabilize(frames, sampleRate, 0.001f)
    val notes = consume(frames).filter { it.note != ShakuhachiNote.REST }

    assertEquals(2, notes.size, "A real amplitude reattack must not disappear: $notes")
    assertFalse(mask[80], "The renewed attack must not be labeled a modulation-only energy dip.")
    assertTrue(mask[40])
    assertTrue(mask[120])
    assertEquals(1_600L, notes.sumOf { it.measuredDurationMs!! })
  }

  @Test
  fun restsAndPostRestAttacksAreNeverFilledOrMasked() {
    val frames =
      frames(168) { index ->
        if (index in 80..87) null else shifted(boundary, 45.0 * sin(2.0 * PI * index / 30.0))
      }.mapIndexed { index, frame -> frame.copy(signalRms = if (index in 80..87) 0f else 0.08f) }

    val mask = TranscriptionPitchStabilizer.stabilize(frames, sampleRate, 0.001f)
    val notes = consume(frames)

    assertTrue((80..87).all { frames[it].selected.pitchHz == null && !mask[it] })
    assertFalse(mask[88])
    assertEquals(2, notes.count { it.note != ShakuhachiNote.REST })
    assertTrue(notes.any { it.note == ShakuhachiNote.REST })
    assertEquals(1_680L, notes.sumOf { it.measuredDurationMs!! })
  }

  @Test
  fun shortQuietGapStaysUnvoicedEvenWithRetainedVoicedHypotheses() {
    val frames =
      frames(164) { index -> shifted(boundary, 45.0 * sin(2.0 * PI * index / 30.0)) }
        .mapIndexed { index, frame ->
          if (index in 80..83) {
            frame.copy(selected = PyinPitchDetector.Candidate(null, 0.1f), signalRms = 0f)
          } else {
            frame
          }
        }
    val mask = TranscriptionPitchStabilizer.stabilize(frames, sampleRate, 0.001f)
    assertTrue((80..83).all { frames[it].selected.pitchHz == null && !mask[it] })
    assertFalse(mask[84])
  }

  @Test
  fun stabilizationRetainsTheSourceSampleClockAndOriginalCandidateObjectsAtEveryRate() {
    for (rate in listOf(8_000, 44_100, 48_000)) {
      val offset = rate * 37
      val frames =
        List(150) { index ->
          val candidate = PyinPitchDetector.Candidate(shifted(boundary, 50.0 * sin(2.0 * PI * index / 35.0)), 0.9f)
          PyinPitchDetector.FrameResult(offset + (index * rate / 100.0).toInt(), listOf(candidate), candidate, 0.05f)
        }
      val starts = frames.map { it.startSample }
      val candidates = frames.map { it.candidates }
      val raw = frames.map { it.selected }
      val rms = frames.map { it.signalRms }

      val mask = TranscriptionPitchStabilizer.stabilize(frames, rate, 0.001f)

      assertEquals(starts, frames.map { it.startSample })
      assertEquals(rms, frames.map { it.signalRms })
      assertEquals(frames.size, mask.size)
      assertEquals(1, frames.map { it.selected.pitchHz }.distinct().size)
      for (index in frames.indices) {
        assertSame(candidates[index], frames[index].candidates)
        assertSame(raw[index], frames[index].candidates.single())
        assertEquals(raw[index].probability, frames[index].selected.probability)
        assertEquals(raw[index].periodicityEvidence, frames[index].selected.periodicityEvidence)
      }
    }
  }

  private fun frames(
    count: Int,
    pitchAt: (Int) -> Float?,
  ): List<PyinPitchDetector.FrameResult> =
    List(count) { index ->
      val candidate = PyinPitchDetector.Candidate(pitchAt(index), 0.9f)
      PyinPitchDetector.FrameResult(index * hop, listOf(candidate), candidate, 0.08f)
    }

  private fun shifted(
    frequency: Double,
    cents: Double,
  ): Float = (frequency * 2.0.pow(cents / 1_200.0)).toFloat()

  private fun consume(frames: List<PyinPitchDetector.FrameResult>): List<com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister> {
    val detector =
      object : PitchDetector {
        private var index = 0

        override fun detectPitch(
          samples: FloatArray,
          sampleRate: Int,
        ): PitchDetector.PitchResult {
          val frame = frames[index.coerceAtMost(frames.lastIndex)]
          index++
          return PitchDetector.PitchResult(frame.selected.pitchHz, frame.selected.probability, 0L, frame.startSample * 1_000L / sampleRate)
        }

        override fun reset() {
          index = 0
        }
      }
    val samples = FloatArray(frames.size * hop) { index -> frames[index / hop].signalRms }
    return FluteTranscriptionEngine(
      pitchDetector = detector,
      frameSize = hop,
      hopSize = hop,
      minConfidence = 0f,
      preserveBriefPitchExcursions = true,
      filterPlayerArticulations = false,
      enableVolumeDynamics = false,
    ).transcribe(samples, sampleRate, FluteTranscriptionEngine.TranscriptionConfig(ShakuhachiLength.L_1_8, 80))
  }
}
