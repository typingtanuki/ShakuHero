package com.shaku.hero.audio

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

/** Changes only the grouping path; source F0, candidate evidence and sample positions remain acoustic observations. */
internal object TranscriptionPitchStabilizer {
  private const val CENTS_PER_LOG_HZ = 1_200.0 / 0.6931471805599453
  private const val MIN_PERIODICITY = 0.5f
  private const val MAX_RECOVERED_GAP_MS = 220.0
  private const val MAX_UNVOICED_GAP_MS = 60.0
  private const val MAX_SPAN_CENTS = 180.0
  private const val MIN_SPAN_CENTS = 30.0
  private const val TURN_CENTS = 20.0
  private const val MIN_HALF_CYCLE_MS = 40.0
  private const val MAX_HALF_CYCLE_MS = 450.0
  private const val MIN_MODULATION_MS = 250.0
  private const val MAX_SLOPE_CENTS_PER_MS = 4.0
  private const val FLAT_CENTS = 8.0
  private const val MAX_FLAT_MS = 140.0
  private const val ATTACK_LOOKBACK_MS = 60.0

  /** True only inside a proven continuous modulation, where an energy dip is not another attack. */
  fun stabilize(
    frames: List<PyinPitchDetector.FrameResult>,
    sampleRate: Int,
    minimumRecoveryRms: Float,
    ensureActive: () -> Unit = {},
  ): BooleanArray {
    val sustainedModulation = BooleanArray(frames.size)
    if (frames.size < 3 || sampleRate <= 0) return sustainedModulation
    val cents = DoubleArray(frames.size) { Double.NaN }
    val scratch = DoubleArray(frames.size)
    val samplesPerMs = sampleRate / 1_000.0

    // A recovered Viterbi dropout can have a very improbable, far-away period. Interpolate only
    // between nearby supported anchors, never across silence or an unsupported unvoiced interval.
    var left = -1
    for (index in frames.indices) {
      if (index % 128 == 0) ensureActive()
      val frame = frames[index]
      val selected = frame.selected
      val pitch = selected.pitchHz
      if (
        frame.signalRms < minimumRecoveryRms ||
        pitch == null ||
        pitch <= 0f ||
        selected.periodicityEvidence < MIN_PERIODICITY
      ) {
        continue
      }
      cents[index] = ln(pitch.toDouble()) * CENTS_PER_LOG_HZ
      if (
        left >= 0 &&
        index > left + 1 &&
        frame.startSample > frames[left].startSample &&
        (frame.startSample - frames[left].startSample) / samplesPerMs <= MAX_RECOVERED_GAP_MS &&
        abs(cents[index] - cents[left]) <= MAX_SPAN_CENTS
      ) {
        var supported = true
        for (gapIndex in left + 1 until index) {
          val gap = frames[gapIndex]
          val progress =
            (gap.startSample - frames[left].startSample).toDouble() /
              (frame.startSample - frames[left].startSample)
          val expectedCents = cents[left] + (cents[index] - cents[left]) * progress
          if (
            gap.signalRms < minimumRecoveryRms ||
            (
              gap.selected.pitchHz == null &&
                (
                  (frame.startSample - frames[left].startSample) / samplesPerMs > MAX_UNVOICED_GAP_MS ||
                    gap.candidates.none { candidate ->
                      val candidatePitch = candidate.pitchHz
                      candidatePitch != null &&
                        candidatePitch > 0f &&
                        candidate.periodicityEvidence >= MIN_PERIODICITY &&
                        abs(ln(candidatePitch.toDouble()) * CENTS_PER_LOG_HZ - expectedCents) <= 35.0
                    }
                )
            )
          ) {
            supported = false
            break
          }
        }
        if (supported) {
          val sampleSpan = frame.startSample - frames[left].startSample
          for (gapIndex in left + 1 until index) {
            val progress = (frames[gapIndex].startSample - frames[left].startSample).toDouble() / sampleSpan
            cents[gapIndex] = cents[left] + (cents[index] - cents[left]) * progress
          }
        }
      }
      left = index
    }
    // Low-evidence tails are usable as shape evidence, but never independently establish a sustain.
    for (index in frames.indices) {
      if (index % 128 == 0) ensureActive()
      val frame = frames[index]
      val pitch = frame.selected.pitchHz
      if (cents[index].isNaN() && frame.signalRms >= minimumRecoveryRms && pitch != null && pitch > 0f) {
        cents[index] = ln(pitch.toDouble()) * CENTS_PER_LOG_HZ
      }
    }

    var start = 0
    var motionAnchor = 0
    var minimum = Double.POSITIVE_INFINITY
    var maximum = Double.NEGATIVE_INFINITY
    for (index in frames.indices) {
      if (index % 128 == 0) ensureActive()
      val value = cents[index]
      val previous = index - 1
      val deltaMs = if (index == 0) 0.0 else (frames[index].startSample - frames[previous].startSample) / samplesPerMs
      val boundary =
        value.isNaN() ||
          (
            index > start &&
              (
                cents[previous].isNaN() ||
                  deltaMs <= 0.0 ||
                  deltaMs > MAX_UNVOICED_GAP_MS ||
                  abs(value - cents[previous]) > MAX_SLOPE_CENTS_PER_MS * deltaMs ||
                  isAttack(frames, index, start, samplesPerMs, minimumRecoveryRms)
              )
          )
      if (boundary) {
        stabilizeRun(frames, cents, scratch, start, index, samplesPerMs, sustainedModulation)
        start = if (value.isNaN()) index + 1 else index
        motionAnchor = start
        minimum = Double.POSITIVE_INFINITY
        maximum = Double.NEGATIVE_INFINITY
      }
      if (value.isNaN()) continue
      minimum = minOf(minimum, value)
      maximum = maxOf(maximum, value)
      if (maximum - minimum > MAX_SPAN_CENTS) {
        stabilizeRun(frames, cents, scratch, start, index, samplesPerMs, sustainedModulation)
        start = index
        motionAnchor = index
        minimum = value
        maximum = value
      }
      if (abs(value - cents[motionAnchor]) > FLAT_CENTS) motionAnchor = index
      if ((frames[index].startSample - frames[motionAnchor].startSample) / samplesPerMs >= MAX_FLAT_MS) {
        // A held nearby pitch is not a vibrato extremum: retain its own transition and duration.
        stabilizeRun(frames, cents, scratch, start, motionAnchor, samplesPerMs, sustainedModulation)
        start = index
        motionAnchor = index
        minimum = value
        maximum = value
      }
    }
    stabilizeRun(frames, cents, scratch, start, frames.size, samplesPerMs, sustainedModulation)
    return sustainedModulation
  }

  private fun isAttack(
    frames: List<PyinPitchDetector.FrameResult>,
    index: Int,
    start: Int,
    samplesPerMs: Double,
    minimumRecoveryRms: Float,
  ): Boolean {
    val rms = frames[index].signalRms
    var minimum = rms
    for (previous in index - 1 downTo start) {
      if ((frames[index].startSample - frames[previous].startSample) / samplesPerMs > ATTACK_LOOKBACK_MS) break
      minimum = minOf(minimum, frames[previous].signalRms)
    }
    return rms >= minimum * 2.5f && rms - minimum >= maxOf(0.003f, minimumRecoveryRms * 2f)
  }

  private fun stabilizeRun(
    frames: List<PyinPitchDetector.FrameResult>,
    cents: DoubleArray,
    scratch: DoubleArray,
    start: Int,
    end: Int,
    samplesPerMs: Double,
    mask: BooleanArray,
  ) {
    if (
      end - start < 3 ||
      (frames[end - 1].startSample - frames[start].startSample) / samplesPerMs < MIN_MODULATION_MS
    ) {
      return
    }
    var minimum = cents[start]
    var maximum = minimum
    var direction = 0
    var extremum = start
    var previousTurn = -1
    var reversals = 0
    var supportedFrames = 0
    for (index in start until end) {
      val value = cents[index]
      minimum = minOf(minimum, value)
      maximum = maxOf(maximum, value)
      if (frames[index].selected.periodicityEvidence >= MIN_PERIODICITY) supportedFrames++
      if (direction == 0) {
        if (abs(value - cents[extremum]) >= TURN_CENTS) {
          direction = if (value > cents[extremum]) 1 else -1
          extremum = index
        }
      } else if ((value - cents[extremum]) * direction >= 0.0) {
        extremum = index
      } else if ((cents[extremum] - value) * direction >= TURN_CENTS) {
        val halfCycleMs =
          if (previousTurn < 0) {
            Double.POSITIVE_INFINITY
          } else {
            (frames[extremum].startSample - frames[previousTurn].startSample) / samplesPerMs
          }
        if (previousTurn >= 0 && halfCycleMs > MAX_HALF_CYCLE_MS) return
        // Ignore very fast little counterturns instead of rejecting an otherwise continuous sustain.
        if (previousTurn < 0 || halfCycleMs >= MIN_HALF_CYCLE_MS) {
          previousTurn = extremum
          reversals++
        }
        direction = -direction
        extremum = index
      }
    }
    if (reversals < 2 || supportedFrames < 3 || maximum - minimum !in MIN_SPAN_CENTS..MAX_SPAN_CENTS) return

    val count = end - start
    for (offset in 0 until count) scratch[offset] = cents[start + offset]
    scratch.sort(0, count)
    val median = if (count % 2 == 0) (scratch[count / 2 - 1] + scratch[count / 2]) * 0.5 else scratch[count / 2]
    val groupingPitch = exp(median / CENTS_PER_LOG_HZ).toFloat()
    for (index in start until end) {
      val frame = frames[index]
      val selected =
        if (frame.selected.pitchHz != null) {
          frame.selected
        } else {
          frame.candidates.first { candidate ->
            val candidatePitch = candidate.pitchHz
            candidatePitch != null &&
              candidatePitch > 0f &&
              candidate.periodicityEvidence >= MIN_PERIODICITY &&
              abs(ln(candidatePitch.toDouble()) * CENTS_PER_LOG_HZ - cents[index]) <= 35.0
          }
        }
      if (selected.pitchHz != groupingPitch) frame.selected = selected.copy(pitchHz = groupingPitch)
      // Keep the onset at each run boundary, including actual repeated attacks and post-rest starts.
      mask[index] = index > start && index < end - 1
    }
  }
}
