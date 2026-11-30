package com.shaku.hero.audio

import kotlin.math.ceil
import kotlin.math.roundToLong

internal interface SampleClockTonePlayer : TonePlayer {
  val sampleRateHz: Int

  fun currentSamplePosition(): Long

  fun beginScheduledPlayback(): Long

  fun schedule(event: TonePlaybackEvent): Boolean
}

internal sealed interface TonePlaybackEvent {
  val generation: Long
  val samplePosition: Long

  class Note(
    override val generation: Long,
    override val samplePosition: Long,
    val durationSamples: Long,
    val frequency: Float,
    val volume: Float,
    val endVolume: Float,
    val attackStrength: Float,
    val releaseStrength: Float,
    val vibrato: Float,
    val tremoloAmplitude: Float,
    val pitchBend: Float,
    val decay: Float,
    val expression: Float,
    val brightness: Float,
    val aftertouch: Float,
    val portamento: Boolean,
    val repeatArticulation: Boolean,
    val retrigger: Boolean = true,
  ) : TonePlaybackEvent

  class Stop(
    override val generation: Long,
    override val samplePosition: Long,
  ) : TonePlaybackEvent
}

internal fun SampleClockTonePlayer.samplesForDurationMs(durationMs: Double): Long =
  if (durationMs <= 0.0) {
    0L
  } else {
    (durationMs * sampleRateHz / 1_000.0).roundToLong().coerceAtLeast(1L)
  }

internal fun SampleClockTonePlayer.elapsedMillisecondsSince(startSample: Long): Long =
  ((currentSamplePosition() - startSample).coerceAtLeast(0L) * 1_000L) / sampleRateHz

internal fun SampleClockTonePlayer.scheduleTone(
  generation: Long,
  samplePosition: Long,
  durationMs: Long,
  frequency: Float,
  volume: Float,
  attackStrength: Float = 1.0f,
  releaseStrength: Float = 0.5f,
  vibrato: Float = 0f,
  tremoloAmplitude: Float = 0f,
  pitchBend: Float = 0f,
  decay: Float = 0f,
  expression: Float = 1.0f,
  brightness: Float = 0.5f,
  aftertouch: Float = 0f,
  portamento: Boolean = false,
  repeatArticulation: Boolean = false,
  retrigger: Boolean = true,
  endVolume: Float = volume,
): Boolean =
  scheduleToneSamples(
    generation = generation,
    samplePosition = samplePosition,
    durationSamples = samplesForDurationMs(durationMs.toDouble()),
    frequency = frequency,
    volume = volume,
    attackStrength = attackStrength,
    releaseStrength = releaseStrength,
    vibrato = vibrato,
    tremoloAmplitude = tremoloAmplitude,
    pitchBend = pitchBend,
    decay = decay,
    expression = expression,
    brightness = brightness,
    aftertouch = aftertouch,
    portamento = portamento,
    repeatArticulation = repeatArticulation,
    retrigger = retrigger,
    endVolume = endVolume,
  )

internal fun SampleClockTonePlayer.scheduleToneSamples(
  generation: Long,
  samplePosition: Long,
  durationSamples: Long,
  frequency: Float,
  volume: Float,
  attackStrength: Float = 1.0f,
  releaseStrength: Float = 0.5f,
  vibrato: Float = 0f,
  tremoloAmplitude: Float = 0f,
  pitchBend: Float = 0f,
  decay: Float = 0f,
  expression: Float = 1.0f,
  brightness: Float = 0.5f,
  aftertouch: Float = 0f,
  portamento: Boolean = false,
  repeatArticulation: Boolean = false,
  retrigger: Boolean = true,
  endVolume: Float = volume,
): Boolean =
  schedule(
    TonePlaybackEvent.Note(
      generation = generation,
      samplePosition = samplePosition,
      durationSamples = durationSamples,
      frequency = frequency,
      volume = volume,
      endVolume = endVolume,
      attackStrength = attackStrength,
      releaseStrength = releaseStrength,
      vibrato = vibrato,
      tremoloAmplitude = tremoloAmplitude,
      pitchBend = pitchBend,
      decay = decay,
      expression = expression,
      brightness = brightness,
      aftertouch = aftertouch,
      portamento = portamento,
      retrigger = retrigger,
      repeatArticulation = repeatArticulation,
    ),
  )

internal class SampleClockTransport(
  private val sampleRateHz: Int,
) {
  private var anchorSample = 0L
  private var anchorPositionMs = 0.0
  private var pausedPositionMs = 0.0
  private var speedFactor = 1.0
  private var loopStartMs: Long? = null
  private var loopEndMs: Long? = null
  private var running = false

  init {
    require(sampleRateHz > 0)
  }

  fun start(
    positionMs: Long,
    samplePosition: Long,
    speed: Float = 1f,
    loopStart: Long? = null,
    loopEnd: Long? = null,
  ) {
    require(speed > 0f)
    anchorSample = samplePosition
    anchorPositionMs = positionMs.toDouble()
    pausedPositionMs = positionMs.toDouble()
    speedFactor = speed.toDouble()
    loopStartMs = loopStart
    loopEndMs = loopEnd
    running = true
  }

  fun startOrResume(
    positionMs: Long,
    samplePosition: Long,
    speed: Float,
  ) {
    require(speed > 0f)
    if (running || pausedPositionMs.toLong() != positionMs) {
      start(positionMs, samplePosition, speed)
      return
    }
    anchorSample = samplePosition
    anchorPositionMs = pausedPositionMs
    speedFactor = speed.toDouble()
    running = true
  }

  fun currentPositionMs(samplePosition: Long): Long = positionAt(samplePosition).toLong()

  private fun positionAt(samplePosition: Long): Double {
    if (!running) return pausedPositionMs
    val elapsedSamples = (samplePosition - anchorSample).coerceAtLeast(0L)
    val unwrappedPosition = anchorPositionMs + (elapsedSamples * 1_000.0 / sampleRateHz * speedFactor)
    val loopStart = loopStartMs
    val loopEnd = loopEndMs
    if (loopStart != null && loopEnd != null && loopEnd > loopStart && unwrappedPosition >= loopEnd.toDouble()) {
      return loopStart.toDouble() + (unwrappedPosition - loopStart.toDouble()) % (loopEnd - loopStart).toDouble()
    }
    return unwrappedPosition
  }

  fun pause(samplePosition: Long): Long {
    pausedPositionMs = positionAt(samplePosition)
    anchorPositionMs = pausedPositionMs
    running = false
    return pausedPositionMs.toLong()
  }

  fun resume(samplePosition: Long) {
    anchorSample = samplePosition
    anchorPositionMs = pausedPositionMs
    running = true
  }

  fun seek(
    positionMs: Long,
    samplePosition: Long,
  ) {
    anchorSample = samplePosition
    anchorPositionMs = positionMs.toDouble()
    pausedPositionMs = positionMs.toDouble()
  }

  fun setSpeed(
    speed: Float,
    samplePosition: Long,
  ) {
    require(speed > 0f)
    val position = positionAt(samplePosition)
    anchorSample = samplePosition
    anchorPositionMs = position
    pausedPositionMs = position
    speedFactor = speed.toDouble()
  }

  fun sampleForPosition(
    positionMs: Long,
    samplePosition: Long,
  ): Long {
    if (!running) return samplePosition
    val remainingMs = (positionMs.toDouble() - positionAt(samplePosition)).coerceAtLeast(0.0)
    val samples = ceil(remainingMs * sampleRateHz / 1_000.0 / speedFactor).toLong()
    return samplePosition + samples
  }
}
