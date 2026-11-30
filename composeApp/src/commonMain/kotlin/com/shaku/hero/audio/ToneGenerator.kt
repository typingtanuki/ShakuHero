package com.shaku.hero.audio

import kotlinx.coroutines.sync.Mutex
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
  private val scheduledEvents = arrayOfNulls<TonePlaybackEvent>(16_384)
  private val scheduleLock = Mutex()

  @Volatile
  private var scheduledWriteIndex = 0L

  @Volatile
  private var scheduledReadIndex = 0L

  @Volatile
  private var scheduleGeneration = 0L

  private var appliedGeneration = 0L

  @Volatile
  private var samplePosition = 0L

  internal val currentSamplePosition: Long
    get() = samplePosition

  private var scheduledNoteEndSample = Long.MAX_VALUE

  internal fun beginScheduledPlayback(): Long {
    while (!scheduleLock.tryLock()) {}
    try {
      scheduleGeneration++
      return scheduleGeneration
    } finally {
      scheduleLock.unlock()
    }
  }

  internal fun schedule(event: TonePlaybackEvent): Boolean {
    while (!scheduleLock.tryLock()) {}
    try {
      if (event.generation != scheduleGeneration) return true
      val writeIndex = scheduledWriteIndex
      if (writeIndex - scheduledReadIndex >= scheduledEvents.size) return false
      scheduledEvents[(writeIndex % scheduledEvents.size).toInt()] = event
      scheduledWriteIndex = writeIndex + 1
      return true
    } finally {
      scheduleLock.unlock()
    }
  }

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
    setVolumeRampSamples(
      start = start,
      end = end,
      durationSamples = (durationMs * sampleRate / 1000f).toLong().coerceAtLeast(1L),
    )
  }

  internal fun setVolumeRampSamples(
    start: Float,
    end: Float,
    durationSamples: Long,
  ) {
    targetVolume = start
    endVolume = end
    volumeRampSamples = durationSamples.coerceAtLeast(1L)
    volumeRampPosition = 0L
  }

  @Volatile
  var isNoteActive: Boolean = false
    set(value) {
      if (value && !field) {
        volumeRampPosition = 0L
        sustainDecayFactor = 1f
        noteStartSample = samplePosition
        activeAttackStep = attackStep
        activeReleaseStep = releaseStep
      } else if (!value && field) {
        noteEndSample = samplePosition
        val actualDurationMs = (noteEndSample - noteStartSample).coerceAtLeast(0L) * 1000f / sampleRate
        if (actualDurationMs < attackDurationMs + releaseDurationMs) {
          activeAttackStep = 1f / (actualDurationMs * 0.3f * sampleRate / 1000f).coerceAtLeast(1f)
          activeReleaseStep = 1f / (actualDurationMs * 0.7f * sampleRate / 1000f).coerceAtLeast(1f)
        } else {
          activeAttackStep = attackStep
          activeReleaseStep = releaseStep
        }
      }
      field = value
    }

  @Volatile
  var attackStrength: Float = 1.0f
    set(value) {
      field = value
      attackDurationMs = 40f / value.coerceAtLeast(0.1f)
      attackStep = 1f / (attackDurationMs * sampleRate / 1000f)
      if (isNoteActive) activeAttackStep = attackStep
    }

  @Volatile
  var releaseStrength: Float = 0.5f
    set(value) {
      field = value
      releaseDurationMs = 75f / value.coerceAtLeast(0.01f)
      releaseStep = 1f / (releaseDurationMs * sampleRate / 1000f)
      if (isNoteActive) activeReleaseStep = releaseStep
    }

  private var attackDurationMs = 40f
  private var releaseDurationMs = 150f
  private var attackStep = 1f / (attackDurationMs * sampleRate / 1000f)
  private var releaseStep = 1f / (releaseDurationMs * sampleRate / 1000f)
  private var activeAttackStep = attackStep
  private var activeReleaseStep = releaseStep

  private var pitchBendFactor = 1f

  private var effectiveTremoloAmplitude = 0f

  private var filterResonance = 0.3

  private val portamentoSpeed = 10.0f / sampleRate

  @Volatile
  var vibratoDepth: Float = 0f

  @Volatile
  var tremoloAmplitude: Float = 0f
    set(value) {
      field = value
      effectiveTremoloAmplitude =
        if (value > 0f) {
          0.5f + (value.coerceIn(0f, 1f) * 0.5f)
        } else {
          0f
        }
    }

  @Volatile
  var pitchBendSemitones: Float = 0f
    set(value) {
      field = value
      pitchBendFactor = 2.0.pow(value.toDouble() / 12.0).toFloat()
    }

  @Volatile
  var decayRate: Float = 0f

  @Volatile
  var expression: Float = 1.0f

  @Volatile
  var brightness: Float = 0.5f

  @Volatile
  var aftertouch: Float = 0f
    set(value) {
      field = value
      filterResonance = 0.3 + (value * 0.4)
    }

  @Volatile
  var portamentoEnabled: Boolean = false

  private var noteStartSample: Long = 0L
  private var noteEndSample: Long = 0L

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
  private var targetAtariFrequencyFactor: Float = 1f

  private var repeatArticulationRemainingSamples = 0
  private val repeatArticulationDurationSamples = (sampleRate * 0.008f).toInt().coerceAtLeast(1)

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

  fun triggerRepeatArticulation() {
    repeatArticulationRemainingSamples = repeatArticulationDurationSamples
    triggerAtari()
  }

  fun nextSample(): Double {
    processScheduledEvents()
    val noteActive = isNoteActive
    val wasSilent = envelopeValue == 0f

    if (noteActive) {
      envelopeValue = (envelopeValue + activeAttackStep).coerceAtMost(1f)
      val decayPerSec = (0.25f / 6f + (decayRate * 0.75f)) * 1.5f
      val decayPerSample = decayPerSec / sampleRate
      sustainDecayFactor = (sustainDecayFactor - decayPerSample).coerceAtLeast(0.1f)
    } else {
      envelopeValue = (envelopeValue - activeReleaseStep).coerceAtLeast(0f)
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
      samplePosition++
      return 0.0
    }

    val bendFactor = pitchBendFactor
    val vLfoVal = sin(lfoPhase)
    lfoPhase += 2.0 * PI * 5.5 / sampleRate
    if (lfoPhase > 2.0 * PI) lfoPhase -= 2.0 * PI

    val vibratoCents = vLfoVal * vibratoDepth.coerceIn(0f, 1f) * 20.0
    val vibratoFactor = 2.0.pow(vibratoCents / 1_200.0).toFloat()
    val targetF = targetFrequency * currentAtariFrequencyFactor * bendFactor * vibratoFactor

    if (portamentoEnabled) {
      currentFreq += (targetF - currentFreq) * portamentoSpeed
    } else {
      currentFreq = targetF
    }

    val tLfoVal = sin(tremoloPhase)
    tremoloPhase += 2.0 * PI * 4.0 / sampleRate
    if (tremoloPhase > 2.0 * PI) tremoloPhase -= 2.0 * PI
    val tremoloFactor = 1.0f - (effectiveTremoloAmplitude * 0.5f * (1.0f + tLfoVal.toFloat()) * 0.5f)

    val rawSignal = sin(phase)
    val cutoff =
      (1000.0 + currentFreq + (targetVolume * 2000.0 * expression) + (brightness * 4000.0) + (vLfoVal * 400.0)).coerceIn(
        20.0,
        20000.0,
      )
    val omega = 2.0 * PI * cutoff / sampleRate
    val f = (1.0 - exp(-omega)).coerceIn(0.0, 0.9)

    if (f4.isNaN()) {
      f1 = 0.0
      f2 = 0.0
      f3 = 0.0
      f4 = 0.0
    }

    val input = rawSignal - (filterResonance * 4.0 * f4)
    f1 += f * (input - f1)
    f2 += f * (f1 - f2)
    f3 += f * (f2 - f3)
    f4 += f * (f3 - f4)

    val rampProgress =
      if (volumeRampSamples > 0L) {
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
    samplePosition++
    return sample
  }

  private fun processScheduledEvents() {
    var generation = scheduleGeneration
    if (generation != appliedGeneration) {
      isNoteActive = false
      scheduledNoteEndSample = Long.MAX_VALUE
      appliedGeneration = generation
    }

    var readIndex = scheduledReadIndex
    var writeIndex = scheduledWriteIndex
    while (readIndex < writeIndex) {
      val slotIndex = (readIndex % scheduledEvents.size).toInt()
      val event = scheduledEvents[slotIndex] ?: break
      generation = scheduleGeneration
      if (event.generation != generation) {
        scheduledEvents[slotIndex] = null
        readIndex++
        continue
      }
      if (generation != appliedGeneration) {
        isNoteActive = false
        scheduledNoteEndSample = Long.MAX_VALUE
        appliedGeneration = generation
      }
      if (event.samplePosition > samplePosition) break

      when (event) {
        is TonePlaybackEvent.Note -> {
          if (event.retrigger) isNoteActive = false
          targetFrequency = event.frequency
          setVolumeRampSamples(event.volume, event.endVolume, event.durationSamples)
          attackStrength = event.attackStrength
          releaseStrength = event.releaseStrength
          vibratoDepth = event.vibrato
          tremoloAmplitude = event.tremoloAmplitude
          pitchBendSemitones = event.pitchBend
          decayRate = event.decay
          expression = event.expression
          brightness = event.brightness
          aftertouch = event.aftertouch
          portamentoEnabled = event.portamento
          isNoteActive = true
          scheduledNoteEndSample = event.samplePosition + event.durationSamples
          if (event.repeatArticulation) triggerRepeatArticulation()
        }
        is TonePlaybackEvent.Stop -> {
          isNoteActive = false
          scheduledNoteEndSample = Long.MAX_VALUE
        }
      }

      scheduledEvents[slotIndex] = null
      readIndex++
      writeIndex = scheduledWriteIndex
    }
    scheduledReadIndex = readIndex

    generation = scheduleGeneration
    if (generation != appliedGeneration) {
      isNoteActive = false
      scheduledNoteEndSample = Long.MAX_VALUE
      appliedGeneration = generation
    }
    if (isNoteActive && scheduledNoteEndSample <= samplePosition) {
      isNoteActive = false
      scheduledNoteEndSample = Long.MAX_VALUE
    }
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
