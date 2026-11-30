package com.shaku.hero.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertTrue

class ShakuhachiSoundModelTest {
  @Test
  fun generatedSamplesStayBoundedAndFingeringChangesTheSpectrum() {
    val closedFingering = ShakuhachiSoundModel(44_100f)
    val openFingering = ShakuhachiSoundModel(44_100f)
    var fingeringDifference = 0f
    var previousSample = 0f

    repeat(8_000) {
      val closedSample = closedFingering.nextSample(220f, 0.8f, 0f)
      val openSample = openFingering.nextSample(220f, 0.8f, 1f)
      assertTrue(closedSample.isFinite() && closedSample in -1f..1f)
      fingeringDifference += kotlin.math.abs(closedSample - openSample)
      previousSample = closedSample
    }

    val transitionedSample = closedFingering.nextSample(330f, 0.8f, 0.5f)
    assertTrue(kotlin.math.abs(transitionedSample - previousSample) < 0.1f)
    assertTrue(fingeringDifference > 1f, "Fingering openness should alter harmonic balance")
  }

  @Test
  fun firstSoundingNoteStartsAtItsTargetPitchAfterSilence() {
    val model = ShakuhachiSoundModel(44_100f)
    repeat(64) { model.nextSample(440f, 0f, 0.5f) }

    val targetFrequency = 220f
    model.nextSample(targetFrequency, 0.8f, 0.5f)

    assertTrue(
      kotlin.math.abs(model.renderedFrequencyHz - targetFrequency) < 0.01f,
      "The first sounding pitch should not glide from the silent-state frequency",
    )
  }

  @Test
  fun repeatArticulationHasABriefAmplitudeDipAndRecovers() {
    val sampleRate = 8_000f
    val frequency = 220f
    val pressure = 0.8f
    val openness = 0.5f
    val model = ShakuhachiSoundModel(sampleRate)
    repeat(800) { model.nextSample(frequency, pressure, openness) }
    val startState = model.snapshot()
    val baseline = FloatArray(64) { model.nextSample(frequency, pressure, openness) }
    val baselineRms = rms(baseline)

    model.restore(startState)
    model.triggerRepeatArticulation()
    val articulated = FloatArray(64) { model.nextSample(frequency, pressure, openness) }
    val recovered = FloatArray(256) { model.nextSample(frequency, pressure, openness) }
    val articulatedRms = rms(articulated)
    val recoveredRms = rms(recovered)

    assertTrue(articulatedRms < baselineRms * 0.65f, "Articulation dip was too weak: $articulatedRms vs $baselineRms")
    assertTrue(recoveredRms > baselineRms * 0.8f, "Tone did not recover after articulation: $recoveredRms vs $baselineRms")
  }

  @Test
  fun generatedToneHasNoBroadbandNoise() {
    val sampleRate = 8_000f
    val frequency = 400f
    val model = ShakuhachiSoundModel(sampleRate)
    repeat(4_000) { model.nextSample(frequency, 0.8f, 0.5f) }
    val samples = FloatArray(8_000) { model.nextSample(frequency, 0.8f, 0.5f) }

    assertTrue(spectralAmplitude(samples, sampleRate, 50f) < 0.01)
  }

  @Test
  fun realisticToneContainsDeeperHarmonics() {
    val sampleRate = 44_100f
    val frequency = 220f
    val model = ShakuhachiSoundModel(sampleRate)
    repeat(3_000) { model.nextSample(frequency, 0.8f, 0.5f) }
    val samples = FloatArray(8_192) { model.nextSample(frequency, 0.8f, 0.5f) }
    val fundamental = harmonicAmplitude(samples, sampleRate, frequency)

    assertTrue(harmonicAmplitude(samples, sampleRate, frequency * 6) / fundamental > 0.005)
    assertTrue(harmonicAmplitude(samples, sampleRate, frequency * 8) / fundamental > 0.002)
  }

  @Test
  fun highRegisterHarmonicsDoNotFoldAtEitherRenderRate() {
    for (sampleRate in listOf(22_050f, 44_100f)) {
      val frequency = sampleRate * (2_500f / 22_050f)
      val model = ShakuhachiSoundModel(sampleRate)
      repeat((sampleRate * 0.2f).toInt()) { model.nextSample(frequency, 0.8f, 1f) }
      val samples = FloatArray(8_192) { model.nextSample(frequency, 0.8f, 1f) }
      val fundamental = harmonicAmplitude(samples, sampleRate, frequency)

      assertTrue(fundamental > 0.0)
      assertTrue(harmonicAmplitude(samples, sampleRate, frequency * 2f) / fundamental > 0.01)
      for (harmonic in 5..8) {
        val foldedFrequency = sampleRate - frequency * harmonic
        val foldedRatio = harmonicAmplitude(samples, sampleRate, foldedFrequency) / fundamental
        assertTrue(
          foldedRatio < 0.001,
          "The folded harmonic $harmonic exceeded the 0.001 relative-amplitude tolerance at $sampleRate Hz: $foldedRatio",
        )
      }
    }
  }

  @Test
  fun highHarmonicsFadeSmoothlyAtNyquistAtBothRenderRates() {
    for (sampleRate in listOf(22_050f, 44_100f)) {
      val nyquist = sampleRate * 0.5f
      var previousRatio: Double? = null
      for (step in 0..14) {
        val relativeNyquist = 0.88f + step * 0.01f
        val frequency = nyquist * relativeNyquist / 8f
        val model = ShakuhachiSoundModel(sampleRate)
        repeat((sampleRate * 0.08f).toInt()) { model.nextSample(frequency, 0.8f, 1f) }
        val samples = FloatArray(4_096) { model.nextSample(frequency, 0.8f, 1f) }
        val fundamental = harmonicAmplitude(samples, sampleRate, frequency)
        val eighthHarmonic = harmonicAmplitude(samples, sampleRate, frequency * 8f)
        val ratio = eighthHarmonic / fundamental

        previousRatio?.let { previous ->
          assertTrue(
            kotlin.math.abs(ratio - previous) < 0.005,
            "The eighth harmonic changed by more than 0.005 per 1%-Nyquist step at $sampleRate Hz: $previous -> $ratio",
          )
        }
        previousRatio = ratio
      }
    }
  }

  private fun harmonicAmplitude(
    samples: FloatArray,
    sampleRate: Float,
    frequency: Float,
  ): Double {
    var real = 0.0
    var imaginary = 0.0
    for (index in samples.indices) {
      val window = 0.5 - 0.5 * cos(2.0 * PI * index / (samples.size - 1))
      val phase = 2.0 * PI * frequency * index / sampleRate
      real += samples[index] * window * cos(phase)
      imaginary -= samples[index] * window * sin(phase)
    }
    return sqrt(real * real + imaginary * imaginary)
  }

  private fun spectralAmplitude(
    samples: FloatArray,
    sampleRate: Float,
    frequency: Float,
  ): Double {
    var real = 0.0
    var imaginary = 0.0
    for (index in samples.indices) {
      val phase = 2.0 * PI * frequency * index / sampleRate
      real += samples[index] * cos(phase)
      imaginary -= samples[index] * sin(phase)
    }
    return sqrt(real * real + imaginary * imaginary)
  }

  private fun rms(samples: FloatArray): Float = sqrt(samples.sumOf { sample -> sample.toDouble() * sample } / samples.size).toFloat()
}
