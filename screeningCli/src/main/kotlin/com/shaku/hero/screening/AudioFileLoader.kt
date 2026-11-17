package com.shaku.hero.screening

import com.shaku.hero.data.AudioFileReader
import java.nio.file.Path
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

private const val TARGET_SAMPLE_RATE_HZ = 16_000
private const val RESAMPLER_RADIUS = 12

internal class AudioFileLoader(
  private val audioFileReader: AudioFileReader,
) {
  fun readMono16k(path: Path): FloatArray {
    var sourceSampleRate = 0
    val samples = FloatArrayBuilder()
    audioFileReader.streamAudioFile(
      path = path.toString(),
      onInfo = { info ->
        require(info.sampleRate > 0) { "Audio file has an invalid sample rate." }
        if (sourceSampleRate == 0) {
          sourceSampleRate = info.sampleRate
        } else {
          require(sourceSampleRate == info.sampleRate) { "Audio sample rate changed while decoding the file." }
        }
      },
      onSamples = samples::append,
    )
    require(sourceSampleRate > 0) { "Audio file did not provide sample-rate metadata." }
    return resampleTo16k(samples.toArray(), sourceSampleRate)
  }
}

internal fun resampleTo16k(
  samples: FloatArray,
  sourceSampleRate: Int,
): FloatArray {
  require(sourceSampleRate > 0) { "sourceSampleRate must be positive." }
  if (samples.isEmpty() || sourceSampleRate == TARGET_SAMPLE_RATE_HZ) return samples

  val outputCountLong =
    ((samples.size.toLong() * TARGET_SAMPLE_RATE_HZ + sourceSampleRate / 2L) / sourceSampleRate)
      .coerceAtLeast(1L)
  require(outputCountLong <= Int.MAX_VALUE) { "Resampled audio exceeds the supported sample count." }
  val outputCount = outputCountLong.toInt()
  val cutoff = minOf(1.0, TARGET_SAMPLE_RATE_HZ.toDouble() / sourceSampleRate) * 0.9
  val output = FloatArray(outputCount)
  for (outputIndex in output.indices) {
    val sourcePosition = outputIndex.toDouble() * sourceSampleRate / TARGET_SAMPLE_RATE_HZ
    val centerIndex = floor(sourcePosition).toInt()
    val firstIndex = centerIndex - RESAMPLER_RADIUS + 1
    val lastIndex = centerIndex + RESAMPLER_RADIUS
    var weightedSum = 0.0
    var weightSum = 0.0
    for (sourceIndex in firstIndex..lastIndex) {
      if (sourceIndex !in samples.indices) continue
      val distance = sourceIndex - sourcePosition
      if (abs(distance) >= RESAMPLER_RADIUS) continue
      val window = 0.5 * (1.0 + cos(PI * distance / RESAMPLER_RADIUS))
      val weight = cutoff * sinc(cutoff * distance) * window
      weightedSum += samples[sourceIndex] * weight
      weightSum += weight
    }
    output[outputIndex] = if (abs(weightSum) < 1e-12) 0f else (weightedSum / weightSum).toFloat()
  }
  return output
}

private fun sinc(value: Double): Double =
  if (abs(value) < 1e-12) {
    1.0
  } else {
    sin(PI * value) / (PI * value)
  }

private class FloatArrayBuilder {
  private var buffer = FloatArray(8_192)
  private var size = 0

  fun append(chunk: FloatArray) {
    require(size <= Int.MAX_VALUE - chunk.size) { "Decoded audio exceeds the supported in-memory sample count." }
    ensureCapacity(size + chunk.size)
    chunk.copyInto(buffer, destinationOffset = size)
    size += chunk.size
  }

  fun toArray(): FloatArray = if (size == buffer.size) buffer else buffer.copyOf(size)

  private fun ensureCapacity(requiredSize: Int) {
    if (requiredSize <= buffer.size) return
    var newCapacity = buffer.size
    while (newCapacity < requiredSize) {
      newCapacity = (newCapacity * 2L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
      require(newCapacity >= requiredSize || newCapacity == Int.MAX_VALUE) {
        "Decoded audio exceeds the supported in-memory sample count."
      }
    }
    buffer = buffer.copyOf(newCapacity)
  }
}
