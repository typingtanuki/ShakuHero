package com.shaku.hero.audio

import com.shaku.hero.data.AudioResourceLimits
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal data class PreparedAudioSamples(
  val samples: FloatArray,
  val sampleRate: Int,
  val sampleCount: Int = samples.size,
)

internal object AudioResampler {
  private const val PHASE_COUNT = 1_024
  private const val FILTER_LOBES = 16

  fun prepare(
    samples: FloatArray,
    sampleRate: Int,
    sampleCount: Int = samples.size,
    ensureActive: () -> Unit = {},
  ): PreparedAudioSamples {
    require(sampleRate in 1..AudioResourceLimits.MAX_SOURCE_SAMPLE_RATE) {
      "Audio sample rate must be between 1 and ${AudioResourceLimits.MAX_SOURCE_SAMPLE_RATE} Hz."
    }
    require(
      sampleCount in 0..AudioResourceLimits.MAX_DECODED_AUDIO_SAMPLE_COUNT &&
        sampleCount <= samples.size,
    ) {
      AudioResourceLimits.MAX_DECODED_AUDIO_ERROR
    }
    ensureActive()
    val targetSampleRate = AudioResourceLimits.ANALYSIS_SAMPLE_RATE
    if (sampleRate <= targetSampleRate) return PreparedAudioSamples(samples, sampleRate, sampleCount)

    val outputSampleCount =
      ((sampleCount.toLong() * targetSampleRate + sampleRate - 1L) / sampleRate).toInt()
    val radius = (FILTER_LOBES * sampleRate + targetSampleRate - 1) / targetSampleRate
    val tapCount = radius * 2 + 1
    val cutoff = targetSampleRate.toDouble() / sampleRate * 0.475
    val coefficients =
      Array(PHASE_COUNT) { phase ->
        if (phase % 64 == 0) ensureActive()
        val fraction = phase.toDouble() / PHASE_COUNT
        FloatArray(tapCount) { tapIndex ->
          val distance = tapIndex - radius - fraction
          val windowPosition = distance / (radius + 1.0)
          val window =
            0.42 +
              0.5 * cos(PI * windowPosition) +
              0.08 * cos(2.0 * PI * windowPosition)
          val sincArgument = 2.0 * cutoff * distance
          val sinc = if (sincArgument == 0.0) 1.0 else sin(PI * sincArgument) / (PI * sincArgument)
          (2.0 * cutoff * sinc * window).toFloat()
        }
      }

    val result = FloatArray(outputSampleCount)
    for (outputIndex in result.indices) {
      if (outputIndex % 1_024 == 0) ensureActive()
      val sourcePosition = outputIndex.toLong() * sampleRate
      val centerIndex = (sourcePosition / targetSampleRate).toInt()
      val remainder = sourcePosition % targetSampleRate
      val phase = (remainder * PHASE_COUNT / targetSampleRate).toInt()
      val weights = coefficients[phase]
      var weightedSample = 0.0
      var weightSum = 0.0
      for (tapIndex in 0 until tapCount) {
        val sampleIndex = centerIndex + tapIndex - radius
        if (sampleIndex in 0 until sampleCount) {
          val weight = weights[tapIndex].toDouble()
          weightedSample += samples[sampleIndex] * weight
          weightSum += weight
        }
      }
      result[outputIndex] = if (weightSum == 0.0) 0.0f else (weightedSample / weightSum).toFloat()
    }
    ensureActive()
    return PreparedAudioSamples(result, targetSampleRate)
  }
}
