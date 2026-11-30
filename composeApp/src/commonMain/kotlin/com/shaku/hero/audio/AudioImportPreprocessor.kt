package com.shaku.hero.audio

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sqrt

@Serializable
enum class AudioPreparationProfile(
  val cliValue: String,
) {
  RAW("raw"),
  ANNOTATION_V1("annotation-v1"),
  ;

  companion object {
    fun fromCliValue(value: String): AudioPreparationProfile? =
      entries.firstOrNull { profile -> profile.cliValue.equals(value, ignoreCase = true) }
  }
}

@Serializable
data class AudioImportPreprocessingReport(
  val profile: AudioPreparationProfile,
  val sourceSampleCount: Long,
  val sourceSampleRate: Int,
  val analysisSampleCount: Int,
  val analysisSampleRate: Int,
  val leadingBlankMs: Long,
  val trailingBlankMs: Long,
  val estimatedNoiseFloorRms: Float,
  val noiseGateThresholdRms: Float,
  val normalizationGain: Float,
)

/** Conservatively conditions an in-memory analysis copy; it never changes the source recording. */
internal object AudioImportPreprocessor {
  private const val FRAME_DURATION_MS = 10
  private const val NOISE_FLOOR_PERCENTILE = 0.1
  private const val NOISE_GATE_MULTIPLIER = 2.0f
  private const val MIN_GATE_THRESHOLD_RATIO = 0.005f
  private const val MAX_GATE_THRESHOLD_RATIO = 0.25f
  private const val MIN_GATE_GAIN = 0.05f
  private const val GATE_CURVE_POWER = 1.5f
  private const val TARGET_PEAK = 0.8f
  private const val MAX_NORMALIZATION_GAIN = 24f
  private const val HIGH_PASS_CUTOFF_HZ = 80.0
  private const val LOW_PASS_CUTOFF_HZ = 8_000.0
  private const val EDGE_THRESHOLD_RATIO = 0.0005f
  private const val EDGE_NOISE_FLOOR_MULTIPLIER = 1.25f
  private const val EDGE_PADDING_MS = 30
  private const val ATTACK_MS = 12.0
  private const val RELEASE_MS = 80.0

  fun processInPlace(
    samples: FloatArray,
    sampleRate: Int,
    profile: AudioPreparationProfile,
    sourceSampleCount: Long = samples.size.toLong(),
    sourceSampleRate: Int = sampleRate,
    ensureActive: () -> Unit = {},
    sampleCount: Int = samples.size,
  ): AudioImportPreprocessingReport {
    require(sampleRate > 0) { "sampleRate must be positive" }
    require(sampleCount in 0..samples.size) { "sampleCount must be between 0 and samples.size" }
    require(sourceSampleCount >= 0L) { "sourceSampleCount must not be negative" }
    require(sourceSampleRate > 0) { "sourceSampleRate must be positive" }
    ensureActive()
    if (sampleCount == 0 || profile == AudioPreparationProfile.RAW) {
      return AudioImportPreprocessingReport(
        profile = profile,
        sourceSampleCount = sourceSampleCount,
        sourceSampleRate = sourceSampleRate,
        analysisSampleCount = sampleCount,
        analysisSampleRate = sampleRate,
        leadingBlankMs = 0L,
        trailingBlankMs = 0L,
        estimatedNoiseFloorRms = 0f,
        noiseGateThresholdRms = 0f,
        normalizationGain = 1f,
      )
    }

    filterRumbleAndHiss(samples, sampleCount, sampleRate, ensureActive)
    val frameSize = (sampleRate.toLong() * FRAME_DURATION_MS / 1000L).toInt().coerceAtLeast(1)
    val frameCount = (sampleCount + frameSize - 1) / frameSize
    val frameRms = FloatArray(frameCount)
    var peakFrameRms = 0f
    for (frameIndex in 0 until frameCount) {
      if (frameIndex % 256 == 0) ensureActive()
      val start = frameIndex * frameSize
      val end = min(sampleCount, start + frameSize)
      var squaredTotal = 0.0
      for (sampleIndex in start until end) {
        if (sampleIndex % 4_096 == 0) ensureActive()
        val value = samples[sampleIndex].toDouble()
        squaredTotal += value * value
      }
      val rms = sqrt(squaredTotal / (end - start)).toFloat()
      frameRms[frameIndex] = rms
      peakFrameRms = max(peakFrameRms, rms)
    }

    if (peakFrameRms == 0f) {
      samples.fill(0f, 0, sampleCount)
      return AudioImportPreprocessingReport(
        profile = profile,
        sourceSampleCount = sourceSampleCount,
        sourceSampleRate = sourceSampleRate,
        analysisSampleCount = sampleCount,
        analysisSampleRate = sampleRate,
        leadingBlankMs = 0L,
        trailingBlankMs = 0L,
        estimatedNoiseFloorRms = 0f,
        noiseGateThresholdRms = 0f,
        normalizationGain = 1f,
      )
    }

    val sortedRms = frameRms.copyOf()
    sortedRms.sort()
    val noiseFloorIndex = (sortedRms.lastIndex * NOISE_FLOOR_PERCENTILE).toInt()
    val estimatedNoiseFloor = sortedRms[noiseFloorIndex]
    val gateThreshold =
      max(estimatedNoiseFloor * NOISE_GATE_MULTIPLIER, peakFrameRms * MIN_GATE_THRESHOLD_RATIO)
        .coerceAtMost(peakFrameRms * MAX_GATE_THRESHOLD_RATIO)
    val edgeThreshold =
      max(estimatedNoiseFloor * EDGE_NOISE_FLOOR_MULTIPLIER, peakFrameRms * EDGE_THRESHOLD_RATIO)
        .coerceAtMost(peakFrameRms)
    val firstActiveFrame = frameRms.indexOfFirst { rms -> rms >= edgeThreshold }
    val lastActiveFrame = frameRms.indexOfLast { rms -> rms >= edgeThreshold }
    if (firstActiveFrame < 0 || lastActiveFrame < firstActiveFrame) {
      samples.fill(0f, 0, sampleCount)
      return AudioImportPreprocessingReport(
        profile = profile,
        sourceSampleCount = sourceSampleCount,
        sourceSampleRate = sourceSampleRate,
        analysisSampleCount = sampleCount,
        analysisSampleRate = sampleRate,
        leadingBlankMs = (sampleCount.toDouble() * 1000.0 / sampleRate).roundToLong(),
        trailingBlankMs = 0L,
        estimatedNoiseFloorRms = estimatedNoiseFloor,
        noiseGateThresholdRms = gateThreshold,
        normalizationGain = 1f,
      )
    }

    val edgePaddingSamples = (sampleRate.toLong() * EDGE_PADDING_MS / 1000L).toInt()
    val activeStartSample = (firstActiveFrame * frameSize - edgePaddingSamples).coerceAtLeast(0)
    val activeEndSample = min(sampleCount, (lastActiveFrame + 1) * frameSize + edgePaddingSamples)
    val frameGains = FloatArray(frameCount)
    val attackCoefficient = smoothingCoefficient(frameSize, sampleRate, ATTACK_MS)
    val releaseCoefficient = smoothingCoefficient(frameSize, sampleRate, RELEASE_MS)
    var gainEnvelope = 0f
    for (frameIndex in 0 until frameCount) {
      if (frameIndex % 256 == 0) ensureActive()
      val frameStart = frameIndex * frameSize
      val frameEnd = min(sampleCount, frameStart + frameSize)
      val targetGain =
        when {
          frameEnd <= activeStartSample || frameStart >= activeEndSample -> 0f
          frameRms[frameIndex] >= gateThreshold -> 1f
          else -> max(MIN_GATE_GAIN, (frameRms[frameIndex] / gateThreshold).pow(GATE_CURVE_POWER))
        }
      val coefficient = if (targetGain > gainEnvelope) attackCoefficient else releaseCoefficient
      gainEnvelope += coefficient * (targetGain - gainEnvelope)
      frameGains[frameIndex] = gainEnvelope
    }

    for (frameIndex in 0 until frameCount) {
      val frameStart = frameIndex * frameSize
      val frameEnd = min(sampleCount, frameStart + frameSize)
      val currentGain = frameGains[frameIndex]
      val nextGain = if (frameIndex + 1 < frameCount) frameGains[frameIndex + 1] else currentGain
      for (sampleIndex in frameStart until frameEnd) {
        if (sampleIndex % 4_096 == 0) ensureActive()
        if (sampleIndex < activeStartSample || sampleIndex >= activeEndSample) {
          samples[sampleIndex] = 0f
        } else {
          val framePosition = (sampleIndex - frameStart).toFloat() / frameSize
          val gain = currentGain + (nextGain - currentGain) * framePosition
          samples[sampleIndex] *= gain
        }
      }
    }

    var peak = 0f
    for (sampleIndex in activeStartSample until activeEndSample) {
      if (sampleIndex % 4_096 == 0) ensureActive()
      peak = max(peak, abs(samples[sampleIndex]))
    }
    val normalizationGain =
      if (peak <= 0f) {
        1f
      } else {
        min(TARGET_PEAK / peak, MAX_NORMALIZATION_GAIN)
      }
    for (sampleIndex in 0 until sampleCount) {
      if (sampleIndex % 4_096 == 0) ensureActive()
      samples[sampleIndex] = (samples[sampleIndex] * normalizationGain).coerceIn(-0.98f, 0.98f)
    }

    return AudioImportPreprocessingReport(
      profile = profile,
      sourceSampleCount = sourceSampleCount,
      sourceSampleRate = sourceSampleRate,
      analysisSampleCount = sampleCount,
      analysisSampleRate = sampleRate,
      leadingBlankMs = (activeStartSample.toDouble() * 1000.0 / sampleRate).roundToLong(),
      trailingBlankMs = ((sampleCount - activeEndSample).toDouble() * 1000.0 / sampleRate).roundToLong(),
      estimatedNoiseFloorRms = estimatedNoiseFloor,
      noiseGateThresholdRms = gateThreshold,
      normalizationGain = normalizationGain,
    )
  }

  private fun filterRumbleAndHiss(
    samples: FloatArray,
    sampleCount: Int,
    sampleRate: Int,
    ensureActive: () -> Unit,
  ) {
    val dt = 1.0 / sampleRate
    val highPassCutoff = min(HIGH_PASS_CUTOFF_HZ, sampleRate * 0.45)
    val lowPassCutoff = min(LOW_PASS_CUTOFF_HZ, sampleRate * 0.45)
    val highPassRc = 1.0 / (2.0 * PI * highPassCutoff)
    val lowPassRc = 1.0 / (2.0 * PI * lowPassCutoff)
    val highPassCoefficient = (highPassRc / (highPassRc + dt)).toFloat()
    val lowPassCoefficient = (dt / (lowPassRc + dt)).toFloat()
    var previousInput = 0f
    var previousHighPass = 0f
    var lowPass = 0f

    for (sampleIndex in 0 until sampleCount) {
      if (sampleIndex % 4_096 == 0) ensureActive()
      val input = samples[sampleIndex].takeIf { sample -> sample.isFinite() } ?: 0f
      val highPass = highPassCoefficient * (previousHighPass + input - previousInput)
      lowPass += lowPassCoefficient * (highPass - lowPass)
      samples[sampleIndex] = lowPass
      previousInput = input
      previousHighPass = highPass
    }
  }

  private fun smoothingCoefficient(
    frameSize: Int,
    sampleRate: Int,
    timeConstantMs: Double,
  ): Float = (1.0 - exp(-frameSize.toDouble() * 1000.0 / (sampleRate * timeConstantMs))).toFloat()
}
