package com.shaku.hero.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * Shared logic for generating flute-like tones using subtractive synthesis.
 * Implementation based on "Practical Flute Synthesis" (Sound on Sound).
 */
class ToneGenerator(
  private val sampleRate: Float,
) {
  @Volatile
  var targetFrequency: Float = 440f

  @Volatile
  var targetVolume: Float = 0f

  @Volatile
  var endVolume: Float = 0f

  @Volatile
  var volumeRampSamples: Long = 0L

  @Volatile
  private var volumeRampPosition: Long = 0L

  fun setVolumeRamp(
    start: Float,
    end: Float,
    durationMs: Long,
  ) {
    targetVolume = start
    endVolume = end
    volumeRampSamples = (durationMs * sampleRate / 1000f).toLong().coerceAtLeast(1L)
    volumeRampPosition = 0L
  }

  @Volatile
  var isNoteActive: Boolean = false
    set(value) {
      if (value && !field) {
        volumeRampPosition = 0L
        sustainDecayFactor = 1f
        noteStartTime = MonotonicTime.nowMs()
      } else if (!value && field) {
        noteEndTime = MonotonicTime.nowMs()
      }
      field = value
    }

  @Volatile
  var attackStrength: Float = 1.0f

  @Volatile
  var releaseStrength: Float = 0.5f

  @Volatile
  var vibratoDepth: Float = 0f

  @Volatile
  var tremoloAmplitude: Float = 0f

  @Volatile
  var pitchBendSemitones: Float = 0f

  @Volatile
  var decayRate: Float = 0f

  @Volatile
  var expression: Float = 1.0f

  @Volatile
  var brightness: Float = 0.5f

  @Volatile
  var aftertouch: Float = 0f

  @Volatile
  var portamentoEnabled: Boolean = false

  private var noteStartTime: Long = 0
  private var noteEndTime: Long = 0

  private var phase: Double = 0.0
  private var lfoPhase: Double = 0.0
  private var tremoloPhase: Double = 0.0
  private var envelopeValue: Float = 0f
  private var sustainDecayFactor: Float = 1f

  // Note changes can arrive before the preceding envelope has reached silence.
  private val gainSmoothingStep = (1.0 - exp(-1.0 / (sampleRate * 0.005))).toFloat()
  private var smoothedGain = 0f
  private var currentFreq: Float = 440f

  internal val renderedFrequencyHz: Float
    get() = currentFreq

  internal val renderedEnvelope: Float
    get() = envelopeValue

  // Filter state (4-pole LPF)
  private var f1: Double = 0.0
  private var f2: Double = 0.0
  private var f3: Double = 0.0
  private var f4: Double = 0.0

  @Volatile
  private var atariRemainingSamples: Int = 0
  private val atariDurationSamples = (sampleRate * 0.015f).toInt().coerceAtLeast(1)

  @Volatile
  internal var currentAtariFrequencyFactor: Float = 1f
    private set

  @Volatile
  private var targetAtariFrequencyFactor = 1f

  fun triggerAtari(atariFrequency: Float? = null) {
    atariRemainingSamples = atariDurationSamples
    val rawFrequencyFactor =
      if (atariFrequency != null && targetFrequency > 0f) {
        atariFrequency / targetFrequency
      } else {
        0.94f
      }
    targetAtariFrequencyFactor = 1f + (rawFrequencyFactor - 1f) * 0.15f
    currentAtariFrequencyFactor = 1f
  }

  @Volatile
  private var repeatArticulationRemainingSamples: Int = 0
  private val repeatArticulationDurationSamples = (sampleRate * 0.008f).toInt().coerceAtLeast(1)

  fun triggerRepeatArticulation() {
    repeatArticulationRemainingSamples = repeatArticulationDurationSamples
    triggerAtari()
  }

  fun nextSample(): Double {
    val noteActive = isNoteActive

    var attackMs = 40f / attackStrength.coerceAtLeast(0.1f)
    var releaseMs = 75f / releaseStrength.coerceAtLeast(0.01f)

    if (!noteActive && noteEndTime > noteStartTime) {
      val actualDuration = (noteEndTime - noteStartTime).toFloat()
      if (actualDuration < (attackMs + releaseMs)) {
        attackMs = actualDuration * 0.3f
        releaseMs = actualDuration * 0.7f
      }
    }

    val attackStep = 1f / ((attackMs / 1000f) * sampleRate)
    val releaseStep = 1f / ((releaseMs / 1000f) * sampleRate)
    val wasSilent = envelopeValue == 0f

    if (noteActive) {
      envelopeValue = (envelopeValue + attackStep).coerceAtMost(1f)
      val decayPerSec = (0.25f / 6f + (decayRate * 0.75f)) * 1.5f
      val decayPerSample = decayPerSec / sampleRate
      sustainDecayFactor = (sustainDecayFactor - decayPerSample).coerceAtLeast(0.1f)
    } else {
      envelopeValue = (envelopeValue - releaseStep).coerceAtLeast(0f)
    }

    if (envelopeValue <= 0f && !noteActive) {
      phase = 0.0
      lfoPhase = 0.0
      tremoloPhase = 0.0
      f1 = 0.0
      f2 = 0.0
      f3 = 0.0
      f4 = 0.0
      atariRemainingSamples = 0
      currentAtariFrequencyFactor = 1f
      return 0.0
    }

    val bendFactor = 2.0.pow(pitchBendSemitones.toDouble() / 12.0).toFloat()
    val vLfoVal = sin(lfoPhase)
    lfoPhase += 2.0 * PI * 5.5 / sampleRate
    if (lfoPhase > 2.0 * PI) lfoPhase -= 2.0 * PI

    val vibratoCents = vLfoVal * vibratoDepth.coerceIn(0f, 1f) * 20.0
    val vibratoFactor = 2.0.pow(vibratoCents / 1_200.0).toFloat()

    val targetF = targetFrequency * currentAtariFrequencyFactor * bendFactor * vibratoFactor

    // Portamento: smooth frequency transition
    if (portamentoEnabled) {
      val portamentoSpeed = 10.0f / sampleRate // Adjust speed as needed
      currentFreq += (targetF - currentFreq) * portamentoSpeed
    } else {
      currentFreq = targetF
    }

    val tLfoVal = sin(tremoloPhase)
    tremoloPhase += 2.0 * PI * 4.0 / sampleRate
    if (tremoloPhase > 2.0 * PI) tremoloPhase -= 2.0 * PI

    // Map tremoloAmplitude > 0 to range [0.5, 1.0]
    val effectiveTremolo =
      if (tremoloAmplitude > 0f) {
        0.5f + (tremoloAmplitude.coerceIn(0f, 1f) * 0.5f)
      } else {
        0f
      }
    val tremoloFactor = 1.0f - (effectiveTremolo * 0.5f * (1.0f + tLfoVal.toFloat()) * 0.5f)

    val rawSignal = sin(phase)

    // Aftertouch affects filter resonance or brightness
    val res = 0.3 + (aftertouch * 0.4)
    // Brightness affects cutoff
    val cutoff =
      (1000.0 + currentFreq + (targetVolume * 2000.0 * expression) + (brightness * 4000.0) + (vLfoVal * 400.0)).coerceIn(
        20.0,
        20000.0,
      )

    // More stable filter mapping
    val omega = 2.0 * PI * cutoff / sampleRate
    val f = (1.0 - exp(-omega)).coerceIn(0.0, 0.9)

    // Handle potential filter instability
    if (f4.isNaN()) {
      f1 = 0.0
      f2 = 0.0
      f3 = 0.0
      f4 = 0.0
    }

    val input = rawSignal - (res * 4.0 * f4)
    f1 += f * (input - f1)
    f2 += f * (f1 - f2)
    f3 += f * (f2 - f3)
    f4 += f * (f3 - f4)

    val rampProgress =
      if (noteActive && volumeRampSamples > 0L) {
        (volumeRampPosition.toFloat() / volumeRampSamples).coerceIn(0f, 1f)
      } else {
        0f
      }
    val currentVolume = targetVolume + (endVolume - targetVolume) * rampProgress
    val targetGain = currentVolume * expression * sustainDecayFactor
    smoothedGain =
      if (wasSilent) targetGain else smoothedGain + (targetGain - smoothedGain) * gainSmoothingStep
    if (noteActive && volumeRampSamples > 0L && volumeRampPosition < volumeRampSamples) volumeRampPosition++
    var repeatGain = 1f
    if (repeatArticulationRemainingSamples > 0) {
      val progress =
        (repeatArticulationDurationSamples - repeatArticulationRemainingSamples).toFloat() /
          repeatArticulationDurationSamples
      repeatGain =
        when {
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
      repeatArticulationRemainingSamples--
    }
    val sample = f4 * envelopeValue * smoothedGain * tremoloFactor * repeatGain

    phase += 2.0 * PI * currentFreq / sampleRate
    if (phase > 2.0 * PI) phase -= 2.0 * PI
    updateAtariFrequency()

    return sample
  }

  private fun updateAtariFrequency() {
    if (atariRemainingSamples <= 0) {
      currentAtariFrequencyFactor = 1f
      return
    }

    val progress =
      (atariDurationSamples - atariRemainingSamples).toFloat() /
        atariDurationSamples
    val strikeProgress = if (progress < 0.15f) progress / 0.15f else (progress - 0.15f) / 0.85f
    val easedProgress = strikeProgress.coerceIn(0f, 1f)
    val strength =
      if (progress < 0.15f) {
        easedProgress * easedProgress * (3f - 2f * easedProgress)
      } else {
        1f - easedProgress * easedProgress * (3f - 2f * easedProgress)
      }
    currentAtariFrequencyFactor = 1f + (targetAtariFrequencyFactor - 1f) * strength
    atariRemainingSamples--
  }
}
