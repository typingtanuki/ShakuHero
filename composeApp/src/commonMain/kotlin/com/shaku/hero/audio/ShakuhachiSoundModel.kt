package com.shaku.hero.audio

import kotlin.math.PI
import kotlin.math.sin

class ShakuhachiSoundModel(
  private val sampleRate: Float,
) {
  private val transitionStep = 1f / (sampleRate * 0.015f).coerceAtLeast(1f)
  private val attackStep = 1f / (sampleRate * 0.03f).coerceAtLeast(1f)
  private val releaseStep = 1f / (sampleRate * 0.08f).coerceAtLeast(1f)
  private var phase = 0.0
  private var currentFrequency = 440f
  private var envelope = 0f
  private var noiseState = 1

  init {
    require(sampleRate > 0f)
  }

  fun nextSample(
    frequency: Float,
    breathPressure: Float,
    fingeringOpenness: Float,
  ): Float {
    val targetFrequency = frequency.coerceIn(50f, (sampleRate * 0.12f).coerceAtLeast(50f))
    currentFrequency += (targetFrequency - currentFrequency) * transitionStep
    val pressure = breathPressure.coerceIn(0f, 1f)
    val envelopeStep = if (pressure > envelope) attackStep else releaseStep
    envelope += (pressure - envelope).coerceIn(-envelopeStep, envelopeStep)

    val openness = fingeringOpenness.coerceIn(0f, 1f)
    val fundamental = sin(phase).toFloat()
    val secondHarmonic = sin(phase * 2.0).toFloat() * (0.07f + openness * 0.15f)
    val thirdHarmonic = sin(phase * 3.0).toFloat() * (0.02f + openness * 0.09f)
    val fourthHarmonic = sin(phase * 4.0).toFloat() * (0.01f + openness * 0.04f)
    noiseState = noiseState * 1_664_525 + 1_013_904_223
    val breathNoise = (noiseState shr 16) / 32768f
    val signal = (fundamental + secondHarmonic + thirdHarmonic + fourthHarmonic) * 0.72f + breathNoise * 0.008f

    phase += 2.0 * PI * currentFrequency / sampleRate
    if (phase >= 2.0 * PI) phase -= 2.0 * PI
    return (signal * envelope).coerceIn(-1f, 1f)
  }
}
