package com.shaku.hero.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class SpectrogramData(
  val sampleRate: Int,
  val fftSize: Int,
  val hopSizeSamples: Int,
  val frequencyBandCount: Int,
  val frameCount: Int,
  /** Frame-major, then band-major unsigned intensities in the range 0..255. */
  val magnitudes: ByteArray,
)

/** Offline, bounded-memory STFT analyzer shared by all platforms. */
internal object SpectrogramAnalyzer {
  internal const val FFT_SIZE = 4096
  private const val HOP_SIZE = FFT_SIZE / 2
  private const val BAND_COUNT = 128
  private const val MIN_FREQUENCY_HZ = 80.0
  private const val MIN_DB = -80.0

  fun analyze(
    samples: FloatArray,
    sampleRate: Int,
    sampleCount: Int = samples.size,
    onProgress: ((Float) -> Unit)? = null,
    ensureActive: () -> Unit = {},
  ): SpectrogramData {
    require(sampleRate > 0) { "sampleRate must be positive" }
    require(sampleCount in 0..samples.size) { "sampleCount must be between 0 and samples.size" }
    ensureActive()
    val frameCount = if (sampleCount == 0) 0 else 1 + (sampleCount - 1) / HOP_SIZE
    val output = ByteArray(frameCount * BAND_COUNT)
    if (frameCount == 0) {
      return SpectrogramData(sampleRate, FFT_SIZE, HOP_SIZE, BAND_COUNT, 0, output)
    }

    val real = DoubleArray(FFT_SIZE)
    val imaginary = DoubleArray(FFT_SIZE)
    val window = DoubleArray(FFT_SIZE)
    var windowSum = 0.0
    for (i in 0 until FFT_SIZE) {
      val value = 0.5 - 0.5 * cos(2.0 * PI * i / (FFT_SIZE - 1))
      window[i] = value
      windowSum += value
    }

    val bandForBin = IntArray(FFT_SIZE / 2 + 1) { -1 }
    val maxFrequency = min(8_000.0, sampleRate / 2.0)
    val minFrequency = min(MIN_FREQUENCY_HZ, maxFrequency)
    val logRange = if (maxFrequency > minFrequency) ln(maxFrequency / minFrequency) else 0.0
    for (bin in 1 until bandForBin.size) {
      val frequency = bin.toDouble() * sampleRate / FFT_SIZE
      if (frequency < minFrequency || frequency > maxFrequency) continue
      val band =
        if (logRange > 0.0) {
          (((ln(frequency / minFrequency) / logRange) * BAND_COUNT).toInt()).coerceIn(0, BAND_COUNT - 1)
        } else {
          BAND_COUNT / 2
        }
      bandForBin[bin] = band
    }

    val bandPeaks = DoubleArray(BAND_COUNT)
    var lastReportedPercent = 0
    for (frame in 0 until frameCount) {
      if (frame % 8 == 0) ensureActive()
      val start = frame * HOP_SIZE
      for (i in 0 until FFT_SIZE) {
        val sampleIndex = start + i
        real[i] = if (sampleIndex < sampleCount) samples[sampleIndex].toDouble() * window[i] else 0.0
        imaginary[i] = 0.0
      }
      fft(real, imaginary)
      bandPeaks.fill(0.0)
      for (bin in 1 until bandForBin.size) {
        val band = bandForBin[bin]
        if (band < 0) continue
        val amplitude = 2.0 * sqrt(real[bin] * real[bin] + imaginary[bin] * imaginary[bin]) / windowSum
        if (amplitude > bandPeaks[band]) bandPeaks[band] = amplitude
      }
      val offset = frame * BAND_COUNT
      for (band in 0 until BAND_COUNT) {
        val amplitude = bandPeaks[band]
        val intensity =
          if (amplitude <= 0.0) {
            0
          } else {
            val db = (20.0 * ln(amplitude) / ln(10.0)).coerceIn(MIN_DB, 0.0)
            (1.0 + (db - MIN_DB) * (254.0 / -MIN_DB)).roundToInt().coerceIn(1, 255)
          }
        output[offset + band] = intensity.toByte()
      }
      if (onProgress != null) {
        val percent = ((frame + 1L) * 100L / frameCount).toInt()
        if (percent != lastReportedPercent) {
          onProgress((frame + 1).toFloat() / frameCount)
          lastReportedPercent = percent
        }
      }
    }
    return SpectrogramData(sampleRate, FFT_SIZE, HOP_SIZE, BAND_COUNT, frameCount, output)
  }

  /** In-place iterative radix-2 Cooley–Tukey transform. */
  private fun fft(
    real: DoubleArray,
    imaginary: DoubleArray,
  ) {
    val size = real.size
    var j = 0
    for (i in 1 until size) {
      var bit = size shr 1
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

    var length = 2
    while (length <= size) {
      val angle = -2.0 * PI / length
      val stepReal = cos(angle)
      val stepImaginary = sin(angle)
      val halfLength = length / 2
      var base = 0
      while (base < size) {
        var twiddleReal = 1.0
        var twiddleImaginary = 0.0
        for (k in 0 until halfLength) {
          val even = base + k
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
        base += length
      }
      length *= 2
    }
  }
}
