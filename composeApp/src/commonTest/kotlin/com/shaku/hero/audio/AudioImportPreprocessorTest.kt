package com.shaku.hero.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AudioImportPreprocessorTest {
  @Test
  fun trimsEdgeNoiseFiltersRumbleAndHissAndNormalizesWithoutShiftingTimeline() {
    val sampleRate = 44_100
    val sourceSamples =
      FloatArray(sampleRate * 2) { sampleIndex ->
        val timeSeconds = sampleIndex.toDouble() / sampleRate
        val note =
          if ((timeSeconds >= 0.5 && timeSeconds < 0.9) || (timeSeconds >= 1.2 && timeSeconds < 1.6)) {
            0.05 * sin(2.0 * PI * 440.0 * timeSeconds)
          } else {
            0.0
          }
        val rumble = 0.0008 * sin(2.0 * PI * 50.0 * timeSeconds)
        val hiss = 0.0008 * sin(2.0 * PI * 12_000.0 * timeSeconds)
        (note + rumble + hiss).toFloat()
      }
    val originalSamples = sourceSamples.copyOf()

    val report =
      AudioImportPreprocessor.processInPlace(
        samples = sourceSamples,
        sampleRate = sampleRate,
        profile = AudioPreparationProfile.ANNOTATION_V1,
      )

    assertEquals(originalSamples.size, sourceSamples.size)
    assertTrue(report.leadingBlankMs in 440L..500L)
    assertTrue(report.trailingBlankMs in 340L..400L)
    assertEquals(0f, sourceSamples.first())
    assertEquals(0f, sourceSamples.last())
    assertTrue(sourceSamples.maxOf { sample -> abs(sample) } in 0.78f..0.82f)
    assertTrue(report.normalizationGain > 1f)
    assertTrue(report.noiseGateThresholdRms > report.estimatedNoiseFloorRms)

    val noteStart = (0.6 * sampleRate).toInt()
    val noteEnd = (0.9 * sampleRate).toInt()
    val originalNoteAmplitude =
      amplitudeAt(originalSamples, noteStart, noteEnd, sampleRate, 440.0)
    val processedNoteAmplitude =
      amplitudeAt(sourceSamples, noteStart, noteEnd, sampleRate, 440.0)
    val originalRumbleToNote =
      amplitudeAt(originalSamples, noteStart, noteEnd, sampleRate, 50.0) / originalNoteAmplitude
    val processedRumbleToNote =
      amplitudeAt(sourceSamples, noteStart, noteEnd, sampleRate, 50.0) / processedNoteAmplitude
    val originalHissToNote =
      amplitudeAt(originalSamples, noteStart, noteEnd, sampleRate, 12_000.0) / originalNoteAmplitude
    val processedHissToNote =
      amplitudeAt(sourceSamples, noteStart, noteEnd, sampleRate, 12_000.0) / processedNoteAmplitude
    assertTrue(processedRumbleToNote < originalRumbleToNote * 0.75)
    assertTrue(processedHissToNote < originalHissToNote * 0.75)

    val gapStart = (0.95 * sampleRate).toInt()
    val gapEnd = (1.15 * sampleRate).toInt()
    val originalNoiseToNoteRatio = rms(originalSamples, gapStart, gapEnd) / rms(originalSamples, noteStart, noteEnd)
    val processedNoiseToNoteRatio = rms(sourceSamples, gapStart, gapEnd) / rms(sourceSamples, noteStart, noteEnd)
    assertTrue(processedNoiseToNoteRatio < originalNoiseToNoteRatio * 0.75)
  }

  @Test
  fun preservesQuietBoundaryNotesBesideALoudCenterEvent() {
    val sampleRate = 16_000
    val sourceSamples =
      FloatArray(sampleRate * 3) { sampleIndex ->
        val timeSeconds = sampleIndex.toDouble() / sampleRate
        val amplitude =
          when {
            timeSeconds >= 0.2 && timeSeconds < 0.45 -> 0.0002
            timeSeconds >= 1.0 && timeSeconds < 1.5 -> 0.05
            timeSeconds >= 2.55 && timeSeconds < 2.8 -> 0.0002
            else -> 0.0
          }
        (amplitude * sin(2.0 * PI * 440.0 * timeSeconds)).toFloat()
      }
    val originalSamples = sourceSamples.copyOf()

    val report =
      AudioImportPreprocessor.processInPlace(
        samples = sourceSamples,
        sampleRate = sampleRate,
        profile = AudioPreparationProfile.ANNOTATION_V1,
      )

    assertEquals(originalSamples.size, sourceSamples.size)
    assertEquals(originalSamples.size.toLong(), report.sourceSampleCount)
    assertEquals(sampleRate, report.sourceSampleRate)
    assertEquals(originalSamples.size, report.analysisSampleCount)
    assertTrue(report.leadingBlankMs in 150L..200L)
    assertTrue(report.trailingBlankMs in 150L..200L)
    val leadingStart = (0.25 * sampleRate).toInt()
    val leadingEnd = (0.4 * sampleRate).toInt()
    val trailingStart = (2.6 * sampleRate).toInt()
    val trailingEnd = (2.75 * sampleRate).toInt()
    assertTrue(rms(sourceSamples, leadingStart, leadingEnd) > rms(originalSamples, leadingStart, leadingEnd) * 5.0)
    assertTrue(rms(sourceSamples, trailingStart, trailingEnd) > rms(originalSamples, trailingStart, trailingEnd) * 5.0)
    assertEquals(0f, sourceSamples.first())
    assertEquals(0f, sourceSamples.last())
  }

  @Test
  fun silentAudioRemainsSilent() {
    val samples = FloatArray(44_100)

    val report =
      AudioImportPreprocessor.processInPlace(
        samples = samples,
        sampleRate = 44_100,
        profile = AudioPreparationProfile.ANNOTATION_V1,
      )

    assertTrue(samples.all { sample -> sample == 0f })
    assertEquals(1f, report.normalizationGain)
    assertEquals(0f, report.noiseGateThresholdRms)
  }

  @Test
  fun rejectsInvalidSampleRate() {
    assertFailsWith<IllegalArgumentException> {
      AudioImportPreprocessor.processInPlace(
        samples = floatArrayOf(0.1f),
        sampleRate = 0,
        profile = AudioPreparationProfile.ANNOTATION_V1,
      )
    }
  }

  private fun rms(
    samples: FloatArray,
    start: Int,
    end: Int,
  ): Double {
    var sumSquares = 0.0
    for (index in start until end) {
      val sample = samples[index].toDouble()
      sumSquares += sample * sample
    }
    return sqrt(sumSquares / (end - start))
  }

  private fun amplitudeAt(
    samples: FloatArray,
    start: Int,
    end: Int,
    sampleRate: Int,
    frequencyHz: Double,
  ): Double {
    var real = 0.0
    var imaginary = 0.0
    for (index in start until end) {
      val angle = 2.0 * PI * frequencyHz * (index - start) / sampleRate
      val sample = samples[index].toDouble()
      real += sample * cos(angle)
      imaginary += sample * sin(angle)
    }
    return 2.0 * sqrt(real * real + imaginary * imaginary) / (end - start)
  }
}
