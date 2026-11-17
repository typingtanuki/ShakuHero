package com.shaku.hero.screening

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val FFT_SIZE = 4_096
private const val FFT_HOP_SIZE = 2_048
private const val MIN_FREQUENCY_HZ = 80f
private const val MAX_FREQUENCY_HZ = 2_500f
private const val MIN_PEAK_POWER_RATIO = 0.04f
private const val PEAK_FREQUENCY_TOLERANCE = 0.02f
private const val MAX_PEAKS = 8

internal fun isHarmonicPitchPair(
  firstHz: Float,
  secondHz: Float,
): Boolean {
  val ratio = maxOf(firstHz, secondHz) / minOf(firstHz, secondHz)
  if (ratio < 1.04f) return true
  for (harmonic in 2..8) {
    if (abs(ratio - harmonic) / harmonic <= 0.04f) return true
  }
  return false
}

/** Uses repeated spectral peaks so broadband transients alone do not count as multiple pitches. */
internal class SpectralMultiPitchAnalyzer {
  private val real = FloatArray(FFT_SIZE)
  private val imaginary = FloatArray(FFT_SIZE)
  private val window = FloatArray(FFT_SIZE) { index -> (0.5 - 0.5 * cos(2.0 * PI * index / (FFT_SIZE - 1))).toFloat() }
  private val twiddleReal = FloatArray(FFT_SIZE / 2) { index -> cos(2.0 * PI * index / FFT_SIZE).toFloat() }
  private val twiddleImaginary = FloatArray(FFT_SIZE / 2) { index -> -sin(2.0 * PI * index / FFT_SIZE).toFloat() }
  private val peakBins = IntArray(MAX_PEAKS)
  private val peakPowers = FloatArray(MAX_PEAKS)
  private val selectedFrequencyHz = FloatArray(2)

  fun multiPitchFrameFraction(samples: FloatArray): Float {
    if (samples.size < FFT_SIZE) return 0f
    val frameCount = (samples.size - FFT_SIZE) / FFT_HOP_SIZE + 1
    val firstFrequencyByFrame = FloatArray(frameCount)
    val secondFrequencyByFrame = FloatArray(frameCount)
    var frameIndex = 0
    var startSample = 0
    while (startSample + FFT_SIZE <= samples.size) {
      if (findIndependentPeaks(samples, startSample)) {
        firstFrequencyByFrame[frameIndex] = selectedFrequencyHz[0]
        secondFrequencyByFrame[frameIndex] = selectedFrequencyHz[1]
      }
      frameIndex++
      startSample += FFT_HOP_SIZE
    }

    var largestStableGroup = 0
    for (index in 0 until frameCount) {
      val firstHz = firstFrequencyByFrame[index]
      val secondHz = secondFrequencyByFrame[index]
      if (firstHz == 0f || secondHz == 0f) continue
      var stableFrames = 0
      for (otherIndex in 0 until frameCount) {
        if (hasMatchingPitchPair(firstHz, secondHz, firstFrequencyByFrame[otherIndex], secondFrequencyByFrame[otherIndex])) {
          stableFrames++
        }
      }
      largestStableGroup = maxOf(largestStableGroup, stableFrames)
    }
    return largestStableGroup.toFloat() / frameCount
  }

  private fun findIndependentPeaks(
    samples: FloatArray,
    startSample: Int,
  ): Boolean {
    for (index in 0 until FFT_SIZE) {
      real[index] = samples[startSample + index] * window[index]
      imaginary[index] = 0f
    }
    transform()
    var peakCount = 0
    val minBin = (MIN_FREQUENCY_HZ * FFT_SIZE / 16_000f).toInt()
    val maxBin = (MAX_FREQUENCY_HZ * FFT_SIZE / 16_000f).toInt()
    for (bin in minBin..maxBin) {
      val power = real[bin] * real[bin] + imaginary[bin] * imaginary[bin]
      if (power <= powerAt(bin - 1) || power <= powerAt(bin + 1)) continue
      var insertAt = peakCount
      for (index in 0 until peakCount) {
        if (power > peakPowers[index]) {
          insertAt = index
          break
        }
      }
      if (insertAt >= MAX_PEAKS) continue
      val lastIndex = minOf(peakCount, MAX_PEAKS - 1)
      for (index in lastIndex downTo insertAt + 1) {
        peakBins[index] = peakBins[index - 1]
        peakPowers[index] = peakPowers[index - 1]
      }
      peakBins[insertAt] = bin
      peakPowers[insertAt] = power
      peakCount = minOf(peakCount + 1, MAX_PEAKS)
    }
    if (peakCount < 2 || peakPowers[0] == 0f) return false

    val minimumPeakPower = peakPowers[0] * MIN_PEAK_POWER_RATIO
    var selectedCount = 0
    for (peakIndex in 0 until peakCount) {
      if (peakPowers[peakIndex] < minimumPeakPower) break
      val frequencyHz = peakBins[peakIndex] * 16_000f / FFT_SIZE
      var harmonicOfSelectedPeak = false
      for (selectedIndex in 0 until selectedCount) {
        if (isHarmonicPitchPair(selectedFrequencyHz[selectedIndex], frequencyHz)) {
          harmonicOfSelectedPeak = true
          break
        }
      }
      if (harmonicOfSelectedPeak) continue
      selectedFrequencyHz[selectedCount] = frequencyHz
      selectedCount++
      if (selectedCount == 2) return true
    }
    return false
  }

  private fun powerAt(bin: Int): Float = real[bin] * real[bin] + imaginary[bin] * imaginary[bin]

  private fun hasMatchingPitchPair(
    firstHz: Float,
    secondHz: Float,
    otherFirstHz: Float,
    otherSecondHz: Float,
  ): Boolean =
    otherFirstHz != 0f &&
      isFrequencyClose(firstHz, otherFirstHz) &&
      isFrequencyClose(secondHz, otherSecondHz)

  private fun isFrequencyClose(
    firstHz: Float,
    secondHz: Float,
  ): Boolean = abs(firstHz - secondHz) / maxOf(firstHz, secondHz) <= PEAK_FREQUENCY_TOLERANCE

  private fun transform() {
    var reversedIndex = 0
    for (index in 1 until FFT_SIZE) {
      var bit = FFT_SIZE shr 1
      while (reversedIndex and bit != 0) {
        reversedIndex = reversedIndex xor bit
        bit = bit shr 1
      }
      reversedIndex = reversedIndex xor bit
      if (index < reversedIndex) {
        val realValue = real[index]
        real[index] = real[reversedIndex]
        real[reversedIndex] = realValue
        val imaginaryValue = imaginary[index]
        imaginary[index] = imaginary[reversedIndex]
        imaginary[reversedIndex] = imaginaryValue
      }
    }

    var blockSize = 2
    while (blockSize <= FFT_SIZE) {
      val halfBlockSize = blockSize / 2
      val twiddleStride = FFT_SIZE / blockSize
      for (blockStart in 0 until FFT_SIZE step blockSize) {
        for (offset in 0 until halfBlockSize) {
          val evenIndex = blockStart + offset
          val oddIndex = evenIndex + halfBlockSize
          val twiddleIndex = offset * twiddleStride
          val oddReal = real[oddIndex] * twiddleReal[twiddleIndex] - imaginary[oddIndex] * twiddleImaginary[twiddleIndex]
          val oddImaginary = real[oddIndex] * twiddleImaginary[twiddleIndex] + imaginary[oddIndex] * twiddleReal[twiddleIndex]
          real[oddIndex] = real[evenIndex] - oddReal
          imaginary[oddIndex] = imaginary[evenIndex] - oddImaginary
          real[evenIndex] += oddReal
          imaginary[evenIndex] += oddImaginary
        }
      }
      blockSize *= 2
    }
  }
}
