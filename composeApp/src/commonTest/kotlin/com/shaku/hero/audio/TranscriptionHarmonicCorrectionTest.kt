package com.shaku.hero.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class TranscriptionHarmonicCorrectionTest {
  @Test
  fun commonPeriodOfThirdAndFourthHarmonicsUsesSupportedDominantComponent() {
    val fixture = fixture(245f, 980f, 735f, 735f) { time -> tone(735.0, time) + 0.35 * tone(980.0, time) }
    val frame = fixture.frames[35]
    val hypotheses = frame.candidates.toList()
    val alternate = frame.candidates[1]

    correct(fixture)

    assertSame(alternate, frame.selected)
    assertEquals(735f, frame.selected.pitchHz)
    assertEquals(hypotheses, frame.candidates, "Original source hypotheses must remain available")
    assertEquals(245f, frame.candidates.first().pitchHz)
    assertEquals(35 * HOP_SIZE, frame.startSample)
    assertEquals(980f, fixture.frames[20].selected.pitchHz)
    assertEquals(735f, fixture.frames[60].selected.pitchHz)
  }

  @Test
  fun absentAlternateCanBeRecoveredSpectrallyWithoutInventingPyinConfidence() {
    val fixture = fixture(245f, 980f, 735f) { time -> tone(735.0, time) + 0.35 * tone(980.0, time) }

    correct(fixture)

    val selected = fixture.frames[35].selected
    assertTrue(abs(requireNotNull(selected.pitchHz) - 735f) < 4f)
    assertEquals(0f, selected.probability)
    assertEquals(0f, selected.periodicityEvidence)
  }

  @Test
  fun audibleUndecodedBoundaryDoesNotHideTheFollowingAliasOrBecomeVoiced() {
    val fixture = fixture(245f, 980f, 735f, 735f) { time -> tone(735.0, time) + 0.35 * tone(980.0, time) }
    val boundary = PyinPitchDetector.Candidate(null, 0.4f)
    fixture.frames[30].selected = boundary

    correct(fixture)

    assertSame(boundary, fixture.frames[30].selected)
    assertEquals(735f, fixture.frames[35].selected.pitchHz)
  }

  @Test
  fun correctsQuarterPeriodAliasWithoutAssumingOnlyOctaves() {
    val fixture = fixture(245f, 980f, 980f, 980f) { time -> tone(980.0, time) }

    correct(fixture)

    assertEquals(980f, fixture.frames[35].selected.pitchHz)
  }

  @Test
  fun correctsOctaveAliasAtAGenuineAbruptIntervalChange() {
    val fixture = fixture(367.5f, 980f, 735f, 735f) { time -> tone(735.0, time) }

    correct(fixture)

    assertEquals(735f, fixture.frames[35].selected.pitchHz)
    assertEquals(980f, fixture.frames[20].selected.pitchHz)
    assertEquals(735f, fixture.frames[60].selected.pitchHz)
  }

  @Test
  fun genuineShortLowFundamentalIsNotAnAlias() {
    val fixture = fixture(245f, 980f, 735f, 735f) { time -> tone(245.0, time) }
    val selected = fixture.frames[35].selected

    correct(fixture)

    assertSame(selected, fixture.frames[35].selected)
  }

  @Test
  fun genuineLowNoteSurvivesMuchStrongerUpperHarmonics() {
    val fixture =
      fixture(245f, 980f, 735f, 735f) { time ->
        0.1 * tone(245.0, time) + tone(735.0, time) + 0.35 * tone(980.0, time)
      }
    val selected = fixture.frames[35].selected

    correct(fixture)

    assertSame(selected, fixture.frames[35].selected)
  }

  @Test
  fun equallyStrongNonOctaveComponentsRemainUnresolvedRatherThanBecomingARest() {
    val fixture = fixture(245f, 980f, 735f, 735f) { time -> tone(735.0, time) + tone(980.0, time) }
    val selected = fixture.frames[35].selected

    correct(fixture)

    assertSame(selected, fixture.frames[35].selected)
    assertTrue(fixture.frames[35].selected.pitchHz != null)
  }

  @Test
  fun doesNotBridgeAnActualQuietGapOrRestoreUnvoicedFrames() {
    val fixture = fixture(245f, 980f, 735f, 735f) { time -> tone(735.0, time) }
    val quiet = fixture.frames[40]
    val unvoiced = PyinPitchDetector.Candidate(null, 1f)
    fixture.frames[40] = quiet.copy(selected = unvoiced, signalRms = 0f)
    val selected = fixture.frames[35].selected

    correct(fixture)

    assertSame(selected, fixture.frames[35].selected)
    assertNull(fixture.frames[40].selected.pitchHz)
  }

  @Test
  fun sustainedLowerRegisterAndUnboundedEdgesAreNotShortAliases() {
    val fixture = fixture(245f, 980f, 735f, 735f) { time -> tone(735.0, time) }
    for (index in 30 until fixture.frames.size) {
      fixture.frames[index].selected = fixture.frames[35].candidates.first()
    }
    val selected = fixture.frames[35].selected

    correct(fixture)

    assertSame(selected, fixture.frames[35].selected)
    val leading = fixture(245f, 980f, 735f, 735f) { time -> tone(735.0, time) }
    for (index in 0 until 30) leading.frames[index].selected = leading.frames[35].candidates.first()
    correct(leading)
    assertEquals(245f, leading.frames[35].selected.pitchHz)
  }

  @Test
  fun longBoundedExcursionIsNotRewritten() {
    val fixture = fixture(245f, 980f, 735f, 735f) { time -> tone(735.0, time) }
    for (index in 30 until 75) fixture.frames[index].selected = fixture.frames[35].candidates.first()

    correct(fixture)

    assertEquals(245f, fixture.frames[35].selected.pitchHz)
  }

  @Test
  fun silenceMissingSamplesAndInvalidRateDoNotProducePitch() {
    val fixture = fixture(245f, 980f, 735f, 735f) { 0.0 }
    val selected = fixture.frames[35].selected

    correct(fixture)
    TranscriptionHarmonicCorrection.correct(fixture.frames, FloatArray(0), SAMPLE_RATE, 0.001f)
    TranscriptionHarmonicCorrection.correct(fixture.frames, fixture.samples, 0, 0.001f)
    TranscriptionHarmonicCorrection.correct(emptyList(), fixture.samples, SAMPLE_RATE, 0.001f)

    assertSame(selected, fixture.frames[35].selected)
  }

  @Test
  fun unrelatedUpperComponentCannotBeSnappedToTheSurroundingNotes() {
    val fixture = fixture(245f, 1_200f, 1_000f) { time -> tone(735.0, time) }
    val selected = fixture.frames[35].selected

    correct(fixture)

    assertSame(selected, fixture.frames[35].selected)
  }

  @Test
  fun broadbandNoiseCannotSupplyASpectralFundamental() {
    var state = 19
    val fixture =
      fixture(245f, 980f, 735f, 735f) {
        state = state * 1_664_525 + 1_013_904_223
        (state ushr 8).toDouble() / 8_388_608.0 - 1.0
      }
    val selected = fixture.frames[35].selected

    correct(fixture)

    assertSame(selected, fixture.frames[35].selected)
  }

  private data class Fixture(
    val frames: MutableList<PyinPitchDetector.FrameResult>,
    val samples: FloatArray,
  )

  private fun fixture(
    aliasHz: Float,
    leftHz: Float,
    rightHz: Float,
    alternateHz: Float? = null,
    excursion: (Double) -> Double,
  ): Fixture {
    val samples =
      FloatArray(SAMPLE_RATE) { index ->
        val time = index.toDouble() / SAMPLE_RATE
        val value =
          when {
            index < 30 * HOP_SIZE -> tone(leftHz.toDouble(), time)
            index >= 50 * HOP_SIZE -> tone(rightHz.toDouble(), time)
            else -> excursion(time)
          }
        (0.3 * value).toFloat()
      }
    val frames =
      MutableList(91) { index ->
        val pitch =
          when {
            index < 30 -> leftHz
            index >= 50 -> rightHz
            else -> aliasHz
          }
        val selected = PyinPitchDetector.Candidate(pitch, 0.8f, 0.8f)
        val candidates =
          if (index in 30 until 50 && alternateHz != null) {
            listOf(selected, PyinPitchDetector.Candidate(alternateHz, 0.2f, 0.2f))
          } else {
            listOf(selected)
          }
        PyinPitchDetector.FrameResult(index * HOP_SIZE, candidates, selected, 0.2f)
      }
    return Fixture(frames, samples)
  }

  private fun correct(fixture: Fixture) {
    TranscriptionHarmonicCorrection.correct(fixture.frames, fixture.samples, SAMPLE_RATE, 0.001f)
  }

  private fun tone(
    frequency: Double,
    time: Double,
  ): Double = sin(2.0 * PI * frequency * time)

  private companion object {
    const val SAMPLE_RATE = 8_000
    const val HOP_SIZE = 80
  }
}
