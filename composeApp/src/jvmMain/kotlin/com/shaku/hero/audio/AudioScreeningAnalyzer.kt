package com.shaku.hero.audio

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal interface AudioWindowClassifier : AutoCloseable {
  val modelVersion: String

  fun classify(
    samples: FloatArray,
    offset: Int,
    length: Int,
  ): AudioEventEvidence
}

private const val SCREENING_SAMPLE_RATE = 16_000
private const val WINDOW_SECONDS = 5
private const val WINDOW_HOP_SECONDS = 2.5
private const val ACTIVE_RMS_THRESHOLD = 0.004f
private const val MIXED_EVENT_THRESHOLD = 0.18f
private const val MIXED_POLYPHONY_THRESHOLD = 0.25f

@Serializable
enum class ScreeningOutcome {
  @SerialName("solo_likely")
  SOLO_LIKELY,

  @SerialName("mixed")
  MIXED,

  @SerialName("uncertain")
  UNCERTAIN,
}

@Serializable
data class ScreeningEventScore(
  val label: String,
  val score: Float,
)

@Serializable
data class ScreeningWindow(
  val startMs: Long,
  val durationMs: Long,
  val active: Boolean,
  val eventScores: Map<String, Float>,
  val multiplePitchRatio: Float?,
  val topEvents: List<ScreeningEventScore>,
)

@Serializable
data class AudioScreeningReport(
  val path: String,
  val durationMs: Long,
  val contentSha256: String,
  val modelVersion: String,
  val policyVersion: String,
  val outcome: ScreeningOutcome,
  val reasonCodes: List<String>,
  val aggregateScores: Map<String, Float>,
  val activeWindowCount: Int,
  val windows: List<ScreeningWindow>,
  val error: String? = null,
  val classifierScore: Float? = null,
  val classifierModelVersion: String? = null,
)

internal object AudioScreeningAnalyzer {
  private const val POLICY_VERSION = "yamnet-solo-candidate-prototype-1"

  fun analyze(
    path: String,
    samples: FloatArray,
    sampleRate: Int,
    contentSha256: String,
    classifier: AudioWindowClassifier,
    candidateThreshold: Float,
    sampleCount: Int = samples.size,
  ): AudioScreeningReport {
    require(sampleRate > 0) { "Audio sample rate must be positive." }
    require(sampleCount in 1..samples.size) { "Audio contains no samples." }
    require(candidateThreshold in 0f..1f) { "Candidate threshold must be between 0 and 1." }

    val analysisSamples = resample(samples, sampleCount, sampleRate, SCREENING_SAMPLE_RATE)
    val analysisCount = if (sampleRate == SCREENING_SAMPLE_RATE) sampleCount else analysisSamples.size
    val windowSize = WINDOW_SECONDS * SCREENING_SAMPLE_RATE
    val hopSize = (WINDOW_HOP_SECONDS * SCREENING_SAMPLE_RATE).toInt()
    val windows = ArrayList<ScreeningWindow>()
    val aggregateScores =
      linkedMapOf(
        "wind" to 0f,
        "flute" to 0f,
        "voice" to 0f,
        "plucked_strings" to 0f,
        "percussion" to 0f,
        "ensemble" to 0f,
        "multiple_pitch_ratio" to 0f,
      )
    val pitchAnalyzer = PitchMultiplicityAnalyzer(SCREENING_SAMPLE_RATE)
    var activeWindowCount = 0
    var offset = 0

    while (true) {
      val length = min(windowSize, analysisCount - offset)
      val active = rootMeanSquare(analysisSamples, offset, length) >= ACTIVE_RMS_THRESHOLD
      if (active) {
        activeWindowCount++
        val eventEvidence = classifier.classify(analysisSamples, offset, length)
        val multiplePitchRatio = pitchAnalyzer.multiplePitchRatio(analysisSamples, offset, length)
        val scores = eventEvidence.toScoreMap()
        for ((name, score) in scores) {
          aggregateScores[name] = max(aggregateScores.getValue(name), score)
        }
        aggregateScores["multiple_pitch_ratio"] =
          max(aggregateScores.getValue("multiple_pitch_ratio"), multiplePitchRatio)
        windows.add(
          ScreeningWindow(
            startMs = offset * 1000L / SCREENING_SAMPLE_RATE,
            durationMs = length * 1000L / SCREENING_SAMPLE_RATE,
            active = true,
            eventScores = scores,
            multiplePitchRatio = multiplePitchRatio,
            topEvents = eventEvidence.topEvents.map { ScreeningEventScore(it.label, it.score) },
          ),
        )
      } else {
        windows.add(
          ScreeningWindow(
            startMs = offset * 1000L / SCREENING_SAMPLE_RATE,
            durationMs = length * 1000L / SCREENING_SAMPLE_RATE,
            active = false,
            eventScores = emptyMap(),
            multiplePitchRatio = null,
            topEvents = emptyList(),
          ),
        )
      }
      val nextOffset = offset + hopSize
      if (offset + windowSize >= analysisCount || analysisCount - nextOffset < hopSize) break
      offset = nextOffset
    }

    val outcome = decide(aggregateScores, activeWindowCount, candidateThreshold)
    return AudioScreeningReport(
      path = path,
      durationMs = analysisCount * 1000L / SCREENING_SAMPLE_RATE,
      contentSha256 = contentSha256,
      modelVersion = classifier.modelVersion,
      policyVersion = POLICY_VERSION,
      outcome = outcome.first,
      reasonCodes = outcome.second,
      aggregateScores = aggregateScores,
      activeWindowCount = activeWindowCount,
      windows = windows,
    )
  }

  private fun decide(
    scores: Map<String, Float>,
    activeWindowCount: Int,
    candidateThreshold: Float,
  ): Pair<ScreeningOutcome, List<String>> {
    if (activeWindowCount == 0) return ScreeningOutcome.UNCERTAIN to listOf("no_active_audio")

    val voice = scores.getValue("voice")
    val strings = scores.getValue("plucked_strings")
    val percussion = scores.getValue("percussion")
    val ensemble = scores.getValue("ensemble")
    val multiplePitch = scores.getValue("multiple_pitch_ratio")
    if (
      voice >= MIXED_EVENT_THRESHOLD ||
      strings >= MIXED_EVENT_THRESHOLD ||
      percussion >= MIXED_EVENT_THRESHOLD ||
      ensemble >= MIXED_EVENT_THRESHOLD ||
      multiplePitch >= MIXED_POLYPHONY_THRESHOLD
    ) {
      return ScreeningOutcome.MIXED to listOf("competing_audio_evidence")
    }

    val wind = max(scores.getValue("wind"), scores.getValue("flute"))
    if (wind >= candidateThreshold) {
      return ScreeningOutcome.SOLO_LIKELY to listOf("wind_like_audio_candidate", "prototype_requires_review")
    }
    return ScreeningOutcome.UNCERTAIN to listOf("insufficient_shakuhachi_like_evidence")
  }

  private fun AudioEventEvidence.toScoreMap(): Map<String, Float> =
    linkedMapOf(
      "wind" to wind,
      "flute" to flute,
      "voice" to voice,
      "plucked_strings" to pluckedStrings,
      "percussion" to percussion,
      "ensemble" to ensemble,
    )

  private fun resample(
    samples: FloatArray,
    sampleCount: Int,
    sourceRate: Int,
    targetRate: Int,
  ): FloatArray {
    if (sourceRate == targetRate) return samples
    val outputSize = ((sampleCount - 1).toLong() * targetRate / sourceRate + 1L).toInt()
    return FloatArray(outputSize) { outputIndex ->
      val sourcePosition = outputIndex.toDouble() * sourceRate / targetRate
      val leftIndex = sourcePosition.toInt().coerceAtMost(sampleCount - 1)
      val rightIndex = min(leftIndex + 1, sampleCount - 1)
      val fraction = (sourcePosition - leftIndex).toFloat()
      samples[leftIndex] * (1f - fraction) + samples[rightIndex] * fraction
    }
  }

  private fun rootMeanSquare(
    samples: FloatArray,
    offset: Int,
    length: Int,
  ): Float {
    var sumSquares = 0.0
    val end = offset + length
    for (index in offset until end) {
      val sample = samples[index].toDouble()
      sumSquares += sample * sample
    }
    return sqrt(sumSquares / length).toFloat()
  }
}

private class PitchMultiplicityAnalyzer(
  private val sampleRate: Int,
) {
  private val real = DoubleArray(FFT_SIZE)
  private val imaginary = DoubleArray(FFT_SIZE)
  private val magnitudes = DoubleArray(FFT_SIZE / 2 + 1)
  private val window = DoubleArray(FFT_SIZE) { index -> 0.5 - 0.5 * cos(2.0 * PI * index / (FFT_SIZE - 1)) }

  fun multiplePitchRatio(
    samples: FloatArray,
    offset: Int,
    length: Int,
  ): Float {
    var frameOffset = offset
    val end = offset + length
    var frameCount = 0
    var multiplePitchFrames = 0
    while (frameOffset + FFT_SIZE <= end) {
      if (hasIndependentPitchPeaks(samples, frameOffset)) multiplePitchFrames++
      frameCount++
      frameOffset += FFT_HOP
    }
    return if (frameCount == 0) 0f else multiplePitchFrames.toFloat() / frameCount
  }

  private fun hasIndependentPitchPeaks(
    samples: FloatArray,
    offset: Int,
  ): Boolean {
    for (index in 0 until FFT_SIZE) {
      real[index] = samples[offset + index] * window[index]
      imaginary[index] = 0.0
    }
    fft(real, imaginary)
    for (bin in magnitudes.indices) magnitudes[bin] = sqrt(real[bin] * real[bin] + imaginary[bin] * imaginary[bin])

    val minBin = max(1, (MIN_FREQUENCY_HZ * FFT_SIZE / sampleRate).toInt())
    val maxBin = min(magnitudes.lastIndex, (MAX_FREQUENCY_HZ * FFT_SIZE / sampleRate).toInt())
    var bestBin = -1
    var bestSalience = 0.0
    for (bin in minBin..maxBin) {
      if (!isLocalPeak(bin)) continue
      val salience = harmonicSalience(bin, maxBin)
      if (salience > bestSalience) {
        bestBin = bin
        bestSalience = salience
      }
    }
    if (bestBin < 0 || bestSalience <= 0.0) return false

    var secondSalience = 0.0
    for (bin in minBin..maxBin) {
      if (!isLocalPeak(bin) || isHarmonicOf(bin, bestBin)) continue
      val salience = harmonicSalience(bin, maxBin)
      if (salience > secondSalience) secondSalience = salience
    }
    return secondSalience >= bestSalience * SECOND_PITCH_SALIENCE_RATIO
  }

  private fun isLocalPeak(bin: Int): Boolean = magnitudes[bin] >= magnitudes[bin - 1] && magnitudes[bin] > magnitudes[bin + 1]

  private fun harmonicSalience(
    fundamentalBin: Int,
    maxBin: Int,
  ): Double {
    var salience = 0.0
    var harmonic = 1
    while (fundamentalBin * harmonic <= maxBin && harmonic <= MAX_HARMONICS) {
      val target = fundamentalBin * harmonic
      var peak = target
      if (target > 1 && magnitudes[target - 1] > magnitudes[peak]) peak = target - 1
      if (target < magnitudes.lastIndex && magnitudes[target + 1] > magnitudes[peak]) peak = target + 1
      salience += magnitudes[peak] / harmonic
      harmonic++
    }
    return salience
  }

  private fun isHarmonicOf(
    candidateBin: Int,
    fundamentalBin: Int,
  ): Boolean {
    if (kotlin.math.abs(candidateBin - fundamentalBin) <= 2) return true
    val ratio = max(candidateBin, fundamentalBin).toDouble() / min(candidateBin, fundamentalBin)
    val rounded = ratio.roundToInt()
    return rounded >= 2 && rounded <= MAX_HARMONICS && kotlin.math.abs(ratio - rounded) <= HARMONIC_RATIO_TOLERANCE
  }

  private fun fft(
    real: DoubleArray,
    imaginary: DoubleArray,
  ) {
    var j = 0
    for (i in 1 until FFT_SIZE) {
      var bit = FFT_SIZE shr 1
      while (j and bit != 0) {
        j = j xor bit
        bit = bit shr 1
      }
      j = j xor bit
      if (i < j) {
        val realValue = real[i]
        real[i] = real[j]
        real[j] = realValue
        val imaginaryValue = imaginary[i]
        imaginary[i] = imaginary[j]
        imaginary[j] = imaginaryValue
      }
    }

    var blockLength = 2
    while (blockLength <= FFT_SIZE) {
      val angle = -2.0 * PI / blockLength
      val stepReal = cos(angle)
      val stepImaginary = sin(angle)
      val halfLength = blockLength / 2
      var blockStart = 0
      while (blockStart < FFT_SIZE) {
        var twiddleReal = 1.0
        var twiddleImaginary = 0.0
        for (index in 0 until halfLength) {
          val even = blockStart + index
          val odd = even + halfLength
          val oddReal = real[odd] * twiddleReal - imaginary[odd] * twiddleImaginary
          val oddImaginary = real[odd] * twiddleImaginary + imaginary[odd] * twiddleReal
          real[odd] = real[even] - oddReal
          imaginary[odd] = imaginary[even] - oddImaginary
          real[even] += oddReal
          imaginary[even] += oddImaginary
          val nextReal = twiddleReal * stepReal - twiddleImaginary * stepImaginary
          twiddleImaginary = twiddleReal * stepImaginary + twiddleImaginary * stepReal
          twiddleReal = nextReal
        }
        blockStart += blockLength
      }
      blockLength *= 2
    }
  }

  private companion object {
    const val FFT_SIZE = 4096
    const val FFT_HOP = FFT_SIZE / 2
    const val MIN_FREQUENCY_HZ = 80.0
    const val MAX_FREQUENCY_HZ = 1_400.0
    const val MAX_HARMONICS = 8
    const val SECOND_PITCH_SALIENCE_RATIO = 0.5
    const val HARMONIC_RATIO_TOLERANCE = 0.1
  }
}
