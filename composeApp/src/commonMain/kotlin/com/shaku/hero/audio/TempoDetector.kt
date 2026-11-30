package com.shaku.hero.audio

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class TempoEstimate(
  val bpm: Int,
  val confidence: Float,
)

object TempoDetector {
  private const val MIN_BPM = 40
  private const val MAX_BPM = 240
  private const val MIN_CONFIDENCE = 0.2f
  private const val PREFERRED_BPM = 80
  private const val PREFERRED_TEMPO_SCORE_MARGIN = 0.5
  private const val MIN_FASTER_SUBDIVISION_SCORE_RATIO = 0.75
  private const val ENVELOPE_HOP_MILLIS = 10

  fun newSession(
    sampleRate: Int,
    ensureActive: () -> Unit = {},
  ): Session {
    require(sampleRate > 0)
    return Session(sampleRate, ensureActive)
  }

  fun detect(
    samples: FloatArray,
    sampleRate: Int,
    sampleCount: Int = samples.size,
    ensureActive: () -> Unit = {},
  ): TempoEstimate? {
    if (sampleCount == 0 || sampleRate <= 0) return null
    require(sampleCount in 0..samples.size)
    val session = newSession(sampleRate, ensureActive)
    session.addSamples(samples, sampleCount)
    return session.finish()
  }

  fun bpmOrDefault(estimate: TempoEstimate?): Int = estimate?.takeIf { it.confidence >= MIN_CONFIDENCE }?.bpm ?: PREFERRED_BPM

  class Session internal constructor(
    private val sampleRate: Int,
    private val ensureActive: () -> Unit,
  ) {
    private val hopSamples = max(1, sampleRate / (1000 / ENVELOPE_HOP_MILLIS))
    private var onsetStrength = FloatArray(128)
    private var onsetCount = 0
    private var frameSamples = 0
    private var sumSquares = 0.0
    private var previousRms = 0.0
    private var totalOnsetEnergy = 0.0
    private var finished = false
    private var estimate: TempoEstimate? = null

    fun addSamples(
      samples: FloatArray,
      sampleCount: Int = samples.size,
    ) {
      check(!finished) { "Cannot add samples after tempo detection is finished" }
      require(sampleCount in 0..samples.size)
      for (index in 0 until sampleCount) {
        if (index % 4_096 == 0) ensureActive()
        val value = samples[index].toDouble()
        sumSquares += value * value
        frameSamples++
        if (frameSamples == hopSamples) {
          appendRmsFrame()
        }
      }
    }

    fun finish(): TempoEstimate? {
      if (finished) return estimate
      ensureActive()
      finished = true
      estimate = estimateTempo()
      return estimate
    }

    private fun appendRmsFrame() {
      val rms = sqrt(sumSquares / hopSamples)
      val onset = max(0.0, rms - previousRms)
      if (onsetCount == onsetStrength.size) onsetStrength = onsetStrength.copyOf(onsetStrength.size * 2)
      onsetStrength[onsetCount++] = onset.toFloat()
      totalOnsetEnergy += onset * onset
      previousRms = rms
      sumSquares = 0.0
      frameSamples = 0
    }

    private fun estimateTempo(): TempoEstimate? {
      if (onsetCount < 3 || totalOnsetEnergy == 0.0) return null

      val hopMillis = hopSamples * 1000.0 / sampleRate
      val minLag = max(1, (60_000.0 / (MAX_BPM * hopMillis)).roundToInt())
      val maxLag = min((60_000.0 / (MIN_BPM * hopMillis)).roundToInt(), onsetCount / 2)
      if (minLag > maxLag) return null

      val preferredLag = (60_000.0 / (PREFERRED_BPM * hopMillis)).roundToInt()
      var preferredScore = 0.0
      val scoreByLag = DoubleArray(maxLag + 1)
      var bestLag = 0
      var bestScore = 0.0
      for (lag in minLag..maxLag) {
        ensureActive()
        var correlation = 0.0
        for (index in lag until onsetCount) {
          if (index % 4_096 == 0) ensureActive()
          correlation += onsetStrength[index] * onsetStrength[index - lag]
        }
        val score = correlation / totalOnsetEnergy
        scoreByLag[lag] = score
        if (lag == preferredLag) preferredScore = score
        if (score > bestScore) {
          bestScore = score
          bestLag = lag
        }
      }
      if (bestLag == 0) return null

      var selectedLag = bestLag
      var selectedScore = bestScore
      // Strong bar accents can dominate the beat lag; retain faster subdivisions only when their evidence is comparable.
      for (divisor in 2..4) {
        val centerLag = bestLag / divisor
        var fasterLag = 0
        var fasterScore = 0.0
        for (candidateLag in max(minLag, centerLag - 1)..min(maxLag, centerLag + 1)) {
          if (scoreByLag[candidateLag] > fasterScore) {
            fasterScore = scoreByLag[candidateLag]
            fasterLag = candidateLag
          }
        }
        if (
          fasterLag < selectedLag &&
          fasterScore >= bestScore * MIN_FASTER_SUBDIVISION_SCORE_RATIO
        ) {
          selectedLag = fasterLag
          selectedScore = fasterScore
        }
      }

      val prefer80Bpm =
        preferredScore > 0.0 &&
          selectedScore <= preferredScore * (1.0 + PREFERRED_TEMPO_SCORE_MARGIN)
      val finalLag = if (prefer80Bpm) preferredLag else selectedLag
      val finalScore = if (prefer80Bpm) preferredScore else selectedScore
      return TempoEstimate(
        bpm = (60_000.0 / (finalLag * hopMillis)).roundToInt(),
        confidence = finalScore.toFloat(),
      )
    }
  }
}
