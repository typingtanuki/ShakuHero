package com.shaku.hero.audio

import com.shaku.hero.data.AudioResourceLimits
import com.shaku.hero.data.AudioSampleAccumulator
import com.shaku.hero.data.AudioStreamInfo
import com.shaku.hero.data.WavFileParser
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AudioAnalysisPreparationTest {
  @Test
  fun exactFrameCountTakesPrecedenceOverRoundedDuration() {
    val info = AudioStreamInfo(sampleRate = 44_100, channels = 2, durationMs = 1L, frameCount = 45L)
    val accumulator = AudioSampleAccumulator(info.expectedMonoSampleCount())
    val expected = FloatArray(45) { index -> index / 45f }
    accumulator.append(expected)

    assertEquals(45L, info.expectedMonoSampleCount())
    assertContentEquals(expected, accumulator.finish())
  }

  @Test
  fun oversizedDecodedAudioIsRejectedBeforeAllocation() {
    assertFailsWith<IllegalArgumentException> {
      AudioSampleAccumulator(AudioResourceLimits.MAX_DECODED_AUDIO_SAMPLE_COUNT.toLong() + 1L)
    }
  }

  @Test
  fun wavStreamingStopsBetweenDataChunksWhenCancelled() {
    val sampleCount = 20_000
    val wavBytes = createWav(sampleCount)
    var readOffset = 0
    var cancellationChecks = 0
    var sampleBlocks = 0

    assertFailsWith<IllegalStateException> {
      WavFileParser.stream(
        read = { destination, destinationOffset, length ->
          val count = minOf(length, wavBytes.size - readOffset)
          wavBytes.copyInto(destination, destinationOffset, readOffset, readOffset + count)
          readOffset += count
          count
        },
        onInfo = {},
        onSamples = { sampleBlocks++ },
        ensureActive = {
          cancellationChecks++
          if (cancellationChecks == 11) error("cancelled")
        },
      )
    }

    assertEquals(1, sampleBlocks)
    assertTrue(readOffset < wavBytes.size)
  }

  @Test
  fun downsamplingPreservesPitchAndRejectsFrequenciesThatWouldAlias() {
    val sourceRate = 96_000
    val targetRate = AudioResourceLimits.ANALYSIS_SAMPLE_RATE
    val source =
      FloatArray(sourceRate) { index ->
        (
          sin(2.0 * PI * 440.0 * index / sourceRate) +
            0.5 * sin(2.0 * PI * 30_000.0 * index / sourceRate)
        ).toFloat()
      }

    val prepared = AudioResampler.prepare(source, sourceRate) {}

    assertEquals(targetRate, prepared.sampleRate)
    assertEquals(targetRate, prepared.samples.size)
    val start = targetRate / 20
    val end = targetRate - start
    var fundamentalProjection = 0.0
    var aliasProjection = 0.0
    for (index in start until end) {
      fundamentalProjection += prepared.samples[index] * sin(2.0 * PI * 440.0 * index / targetRate)
      aliasProjection += prepared.samples[index] * sin(2.0 * PI * 18_000.0 * index / targetRate)
    }
    val sampleCount = (end - start).toDouble()
    val fundamentalAmplitude = 2.0 * fundamentalProjection / sampleCount
    val aliasAmplitude = 2.0 * aliasProjection / sampleCount

    assertTrue(abs(fundamentalAmplitude - 1.0) < 0.03, "Fundamental amplitude changed: $fundamentalAmplitude")
    assertTrue(abs(aliasAmplitude) < 0.02, "Out-of-band energy aliased into analysis: $aliasAmplitude")
  }

  private fun createWav(sampleCount: Int): ByteArray {
    val dataSize = sampleCount * 2
    val bytes = ByteArray(44 + dataSize)
    putAscii(bytes, 0, "RIFF")
    putInt(bytes, 4, 36 + dataSize)
    putAscii(bytes, 8, "WAVE")
    putAscii(bytes, 12, "fmt ")
    putInt(bytes, 16, 16)
    putShort(bytes, 20, 1)
    putShort(bytes, 22, 1)
    putInt(bytes, 24, 44_100)
    putInt(bytes, 28, 88_200)
    putShort(bytes, 32, 2)
    putShort(bytes, 34, 16)
    putAscii(bytes, 36, "data")
    putInt(bytes, 40, dataSize)
    return bytes
  }

  private fun putAscii(
    bytes: ByteArray,
    offset: Int,
    value: String,
  ) {
    value.encodeToByteArray().copyInto(bytes, offset)
  }

  private fun putShort(
    bytes: ByteArray,
    offset: Int,
    value: Int,
  ) {
    bytes[offset] = value.toByte()
    bytes[offset + 1] = (value ushr 8).toByte()
  }

  private fun putInt(
    bytes: ByteArray,
    offset: Int,
    value: Int,
  ) {
    for (byteIndex in 0 until 4) {
      bytes[offset + byteIndex] = (value ushr (byteIndex * 8)).toByte()
    }
  }
}
