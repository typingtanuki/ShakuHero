package com.shaku.hero.audio

import kotlin.math.PI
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
  var isNoteActive: Boolean = false
    set(value) {
      if (value && !field) {
        sustainDecayFactor = 1f
        lfoPhase = 0.0
        // Record start time to scale envelope for short notes
        noteStartTime = System.currentTimeMillis()
      } else if (!value && field) {
        // Record end time when note is released
        noteEndTime = System.currentTimeMillis()
      }
      field = value
    }

  private var noteStartTime: Long = 0
  private var noteEndTime: Long = 0

  private var phase: Double = 0.0
  private var lfoPhase: Double = 0.0
  private var envelopeValue: Float = 0f
  private var sustainDecayFactor: Float = 1f

  // Filter state (4-pole LPF)
  private var f1: Double = 0.0
  private var f2: Double = 0.0
  private var f3: Double = 0.0
  private var f4: Double = 0.0

  private var atariRemainingSamples: Int = 0
  private val atariDurationSamples = (sampleRate * 0.03f).toInt()
  private var currentFreqFactor: Float = 1.0f

  private val decayPerSample = 0.25f / (6f * sampleRate) // 25% drop over 6s

  fun triggerAtari() {
    atariRemainingSamples = atariDurationSamples
  }

  fun nextSample(): Double {
    val noteActive = isNoteActive

    // Default durations
    var attackMs = 40f
    var releaseMs = 150f

    if (noteActive) {
      // For active notes, we don't know the final duration yet,
      // but we can scale if the note is intended to be short (not applicable here as duration is unknown in nextSample).
      // However, if we know it's a short "tap", we'd need that info.
      // Since duration is external, we assume full attack unless released early.
    } else if (noteEndTime > noteStartTime) {
      val actualDuration = (noteEndTime - noteStartTime).toFloat()
      // If the note was very short, scale the attack and release to fit within the duration
      if (actualDuration < (attackMs + releaseMs)) {
        attackMs = actualDuration * 0.3f
        releaseMs = actualDuration * 0.7f
      }
    }

    val attackStep = 1f / ((attackMs / 1000f) * sampleRate)
    val releaseStep = 1f / ((releaseMs / 1000f) * sampleRate)

    if (noteActive) {
      envelopeValue = (envelopeValue + attackStep).coerceAtMost(1f)
      sustainDecayFactor = (sustainDecayFactor - decayPerSample).coerceAtLeast(0.75f)
    } else {
      envelopeValue = (envelopeValue - releaseStep).coerceAtLeast(0f)
    }

    if (envelopeValue <= 0f && !noteActive) {
      phase = 0.0
      lfoPhase = 0.0
      f1 = 0.0
      f2 = 0.0
      f3 = 0.0
      f4 = 0.0
      return 0.0
    }

    val freq = targetFrequency * currentFreqFactor
    val rawSignal = sin(phase)
    val lfoVal = sin(lfoPhase)
    lfoPhase += 2.0 * PI * 5.5 / sampleRate
    if (lfoPhase > 2.0 * PI) lfoPhase -= 2.0 * PI

    // Filter
    val cutoff = (2000.0 + freq + (targetVolume * 3000.0) + (lfoVal * 400.0)).coerceIn(20.0, 20000.0)
    val f = (2.0 * PI * cutoff / sampleRate).coerceAtMost(1.0)
    val res = 0.3
    val input = rawSignal - (res * 4.0 * f4)
    f1 += f * (input - f1)
    f2 += f * (f1 - f2)
    f3 += f * (f2 - f3)
    f4 += f * (f3 - f4)

    val sample = f4 * envelopeValue * targetVolume * sustainDecayFactor

    phase += 2.0 * PI * freq / sampleRate
    if (phase > 2.0 * PI) phase -= 2.0 * PI

    val targetFreqF = if (atariRemainingSamples > 0) 0.94f else 1.0f
    currentFreqFactor += (targetFreqF - currentFreqFactor) * 0.1f
    if (atariRemainingSamples > 0) atariRemainingSamples--

    return sample
  }
}
