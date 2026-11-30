package com.shaku.hero.audio

import kotlin.math.PI
import kotlin.math.sin

class ShakuhachiSoundModel(
  private val sampleRate: Float,
) {
  private val transitionStep = 1f / (sampleRate * 0.015f).coerceAtLeast(1f)
  private val attackStep = 1f / (sampleRate * 0.03f).coerceAtLeast(1f)
  private val releaseStep = 1f / (sampleRate * 0.08f).coerceAtLeast(1f)
  private val nyquistFrequency = sampleRate * 0.5f
  private val harmonicFadeStartFrequency = nyquistFrequency * 0.9f
  private val harmonicFadeWidth = nyquistFrequency - harmonicFadeStartFrequency
  private val repeatArticulationDurationSamples = (sampleRate * 0.008f).toInt().coerceAtLeast(1)
  private var phase = 0.0
  private var currentFrequency = 440f
  private var envelope = 0f
  private var repeatArticulationRemainingSamples = 0
  private var hasStartedSoundingNote = false

  internal val renderedFrequencyHz: Float
    get() = currentFrequency

  internal val renderedEnvelope: Float
    get() = envelope

  internal data class State(
    val phase: Double,
    val currentFrequency: Float,
    val envelope: Float,
    val repeatArticulationRemainingSamples: Int,
    val hasStartedSoundingNote: Boolean,
  )

  internal fun snapshot(): State =
    State(
      phase,
      currentFrequency,
      envelope,
      repeatArticulationRemainingSamples,
      hasStartedSoundingNote,
    )

  internal fun restore(state: State) {
    phase = state.phase
    currentFrequency = state.currentFrequency
    envelope = state.envelope
    repeatArticulationRemainingSamples = state.repeatArticulationRemainingSamples
    hasStartedSoundingNote = state.hasStartedSoundingNote
  }

  fun triggerRepeatArticulation() {
    repeatArticulationRemainingSamples = repeatArticulationDurationSamples
  }

  init {
    require(sampleRate > 0f)
  }

  fun nextSample(
    frequency: Float,
    breathPressure: Float,
    fingeringOpenness: Float,
  ): Float {
    val targetFrequency = frequency.coerceIn(50f, (sampleRate * 0.12f).coerceAtLeast(50f))
    val pressure = breathPressure.coerceIn(0f, 1f)
    if (!hasStartedSoundingNote && pressure > 0f) {
      currentFrequency = targetFrequency
      hasStartedSoundingNote = true
    } else {
      currentFrequency += (targetFrequency - currentFrequency) * transitionStep
    }
    val envelopeStep = if (pressure > envelope) attackStep else releaseStep
    envelope += (pressure - envelope).coerceIn(-envelopeStep, envelopeStep)

    val openness = fingeringOpenness.coerceIn(0f, 1f)
    var signal = sin(phase).toFloat()
    val secondHarmonicGain = harmonicGain(currentFrequency * 2f)
    if (secondHarmonicGain > 0f) signal += sin(phase * 2.0).toFloat() * (0.07f + openness * 0.15f) * secondHarmonicGain
    val thirdHarmonicGain = harmonicGain(currentFrequency * 3f)
    if (thirdHarmonicGain > 0f) signal += sin(phase * 3.0).toFloat() * (0.02f + openness * 0.09f) * thirdHarmonicGain
    val fourthHarmonicGain = harmonicGain(currentFrequency * 4f)
    if (fourthHarmonicGain > 0f) signal += sin(phase * 4.0).toFloat() * (0.01f + openness * 0.04f) * fourthHarmonicGain
    val fifthHarmonicGain = harmonicGain(currentFrequency * 5f)
    if (fifthHarmonicGain > 0f) signal += sin(phase * 5.0).toFloat() * (0.01f + openness * 0.035f) * fifthHarmonicGain
    val sixthHarmonicGain = harmonicGain(currentFrequency * 6f)
    if (sixthHarmonicGain > 0f) signal += sin(phase * 6.0).toFloat() * (0.006f + openness * 0.025f) * sixthHarmonicGain
    val seventhHarmonicGain = harmonicGain(currentFrequency * 7f)
    if (seventhHarmonicGain > 0f) signal += sin(phase * 7.0).toFloat() * (0.004f + openness * 0.018f) * seventhHarmonicGain
    val eighthHarmonicGain = harmonicGain(currentFrequency * 8f)
    if (eighthHarmonicGain > 0f) signal += sin(phase * 8.0).toFloat() * (0.003f + openness * 0.014f) * eighthHarmonicGain
    val scaledSignal = signal * 0.68f

    phase += 2.0 * PI * currentFrequency / sampleRate
    if (phase >= 2.0 * PI) phase -= 2.0 * PI
    return (scaledSignal * envelope * nextRepeatArticulationGain()).coerceIn(-1f, 1f)
  }

  private fun harmonicGain(frequencyHz: Float): Float {
    if (frequencyHz >= nyquistFrequency) return 0f
    if (frequencyHz <= harmonicFadeStartFrequency) return 1f
    val fadeProgress = (frequencyHz - harmonicFadeStartFrequency) / harmonicFadeWidth
    val smoothFade = fadeProgress * fadeProgress * (3f - 2f * fadeProgress)
    return 1f - smoothFade
  }

  private fun nextRepeatArticulationGain(): Float {
    if (repeatArticulationRemainingSamples <= 0) return 1f
    val progress =
      (repeatArticulationDurationSamples - repeatArticulationRemainingSamples).toFloat() /
        repeatArticulationDurationSamples
    repeatArticulationRemainingSamples--
    return when {
      progress < 0.25f -> {
        val fade = progress / 0.25f
        1f - fade * fade * (3f - 2f * fade)
      }

      progress < 0.375f -> 0f
      else -> {
        val fade = (progress - 0.375f) / 0.625f
        fade * fade * (3f - 2f * fade)
      }
    }
  }
}
