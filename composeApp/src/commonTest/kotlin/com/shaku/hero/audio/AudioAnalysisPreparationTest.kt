package com.shaku.hero.audio

import com.shaku.hero.data.AudioChannelSelection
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

    val decoded = accumulator.finish()
    assertEquals(45L, info.expectedMonoSampleCount())
    assertEquals(45, decoded.sampleCount)
    assertContentEquals(expected, decoded.samples)
  }

  @Test
  fun unknownLengthAccumulatorRetainsValidCountWithoutCompacting() {
    val expected = FloatArray(65_537) { index -> index.toFloat() }
    val accumulator = AudioSampleAccumulator(expectedSampleCount = null)
    accumulator.append(expected.copyOfRange(0, 40_000))
    accumulator.append(expected.copyOfRange(40_000, expected.size))

    val decoded = accumulator.finish()

    assertEquals(expected.size, decoded.sampleCount)
    assertTrue(decoded.samples.size > decoded.sampleCount)
    assertContentEquals(expected, decoded.samples.copyOf(decoded.sampleCount))
  }

  @Test
  fun truncatedAccumulatorRetainsOnlyDecodedSamplesWithoutCompacting() {
    val expected = FloatArray(73) { index -> index / 73f }
    val accumulator = AudioSampleAccumulator(expectedSampleCount = 512L)
    accumulator.append(expected)

    val decoded = accumulator.finish()

    assertEquals(expected.size, decoded.sampleCount)
    assertTrue(decoded.samples.size > decoded.sampleCount)
    assertContentEquals(expected, decoded.samples.copyOf(decoded.sampleCount))
  }

  @Test
  fun resamplerIgnoresSamplesPastValidCount() {
    val expected = FloatArray(64) { index -> sin(2.0 * PI * 330.0 * index / 96_000).toFloat() }
    val padded = FloatArray(128) { index -> if (index < expected.size) expected[index] else 0.75f }

    val expectedPrepared = AudioResampler.prepare(expected, 96_000, ensureActive = {})
    val paddedPrepared =
      AudioResampler.prepare(padded, 96_000, sampleCount = expected.size, ensureActive = {})

    assertEquals(expectedPrepared.sampleCount, paddedPrepared.sampleCount)
    assertContentEquals(expectedPrepared.samples, paddedPrepared.samples)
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
  fun pcm24AndExtensibleWavPreserveStereoChannelSelectionAndFrameClock() {
    val frames =
      arrayOf(
        intArrayOf(0x20_0000, -0x20_0000),
        intArrayOf(0x40_0000, 0x20_0000),
      )
    val expectedSamples =
      mapOf(
        AudioChannelSelection.MIX to floatArrayOf(0f, 0.375f),
        AudioChannelSelection.LEFT to floatArrayOf(0.25f, 0.5f),
        AudioChannelSelection.RIGHT to floatArrayOf(-0.25f, 0.25f),
      )

    for (extensible in listOf(false, true)) {
      val wavBytes = createPcm24Wav(frames, extensible)
      val originalBytes = wavBytes.copyOf()
      for (selection in AudioChannelSelection.entries) {
        val parsed = WavFileParser.parse(wavBytes, selection)
        var readOffset = 0
        var streamInfo: AudioStreamInfo? = null
        val streamedSamples = ArrayList<Float>()
        WavFileParser.stream(
          read = { destination, destinationOffset, length ->
            val count = minOf(length, wavBytes.size - readOffset)
            wavBytes.copyInto(destination, destinationOffset, readOffset, readOffset + count)
            readOffset += count
            count
          },
          onInfo = { info -> streamInfo = info },
          onSamples = { chunk -> streamedSamples.addAll(chunk.toList()) },
          channelSelection = selection,
        )

        val expected = checkNotNull(expectedSamples[selection])
        assertEquals(8_000, parsed.sampleRate)
        assertEquals(2, parsed.channels)
        assertContentEquals(expected, parsed.samples)
        assertEquals(8_000, checkNotNull(streamInfo).sampleRate)
        assertEquals(2, streamInfo?.channels)
        assertEquals(2L, streamInfo?.frameCount)
        assertContentEquals(expected, streamedSamples.toFloatArray())
      }
      assertContentEquals(originalBytes, wavBytes)
    }
    val monoBytes = createPcm24Wav(arrayOf(intArrayOf(0x20_0000)), extensible = false)
    val mono = WavFileParser.parse(monoBytes, AudioChannelSelection.RIGHT)
    assertContentEquals(floatArrayOf(0.25f), mono.samples)
    var monoReadOffset = 0
    val streamedMonoSamples = ArrayList<Float>()
    WavFileParser.stream(
      read = { destination, destinationOffset, length ->
        val count = minOf(length, monoBytes.size - monoReadOffset)
        monoBytes.copyInto(destination, destinationOffset, monoReadOffset, monoReadOffset + count)
        monoReadOffset += count
        count
      },
      onInfo = {},
      onSamples = { chunk -> streamedMonoSamples.addAll(chunk.toList()) },
      channelSelection = AudioChannelSelection.RIGHT,
    )
    assertContentEquals(mono.samples, streamedMonoSamples.toFloatArray())
  }

  @Test
  fun extensibleWavRejectsUnknownSubformatWithSpecificError() {
    val wavBytes =
      createPcm24Wav(
        arrayOf(intArrayOf(0, 0)),
        extensible = true,
      ).also { bytes -> bytes[44] = 6 }

    val exception = assertFailsWith<IllegalArgumentException> { WavFileParser.parse(wavBytes) }

    assertEquals("Unsupported WAV extensible subformat", exception.message)
  }

  @Test
  fun extensibleFloatWavUsesTheIeeeFloatSubtype() {
    val wavBytes = createExtensibleFloat32Wav()

    val left = WavFileParser.parse(wavBytes, AudioChannelSelection.LEFT)
    val right = WavFileParser.parse(wavBytes, AudioChannelSelection.RIGHT)

    assertContentEquals(floatArrayOf(0.25f, 0.5f), left.samples)
    assertContentEquals(floatArrayOf(-0.25f, 0.25f), right.samples)
  }

  @Test
  fun extensiblePcmHonorsValidBitsInItsContainer() {
    val decoded = WavFileParser.parse(createExtensiblePcm32Valid24Wav())

    assertEquals(1, decoded.channels)
    assertContentEquals(floatArrayOf(0.25f), decoded.samples)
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

  private fun createPcm24Wav(
    frames: Array<IntArray>,
    extensible: Boolean,
  ): ByteArray {
    val channels = frames.first().size
    val blockAlign = channels * 3
    val formatChunkSize = if (extensible) 40 else 16
    val dataHeaderOffset = 20 + formatChunkSize
    val dataOffset = dataHeaderOffset + 8
    val dataSize = frames.size * blockAlign
    val bytes = ByteArray(dataOffset + dataSize)
    putAscii(bytes, 0, "RIFF")
    putInt(bytes, 4, bytes.size - 8)
    putAscii(bytes, 8, "WAVE")
    putAscii(bytes, 12, "fmt ")
    putInt(bytes, 16, formatChunkSize)
    putShort(bytes, 20, if (extensible) 0xFFFE else 1)
    putShort(bytes, 22, channels)
    putInt(bytes, 24, 8_000)
    putInt(bytes, 28, 8_000 * blockAlign)
    putShort(bytes, 32, blockAlign)
    putShort(bytes, 34, 24)
    if (extensible) {
      putShort(bytes, 36, 22)
      putShort(bytes, 38, 24)
      putInt(bytes, 40, 3)
      byteArrayOf(1, 0, 0, 0, 0, 0, 16, 0, -128, 0, 0, -86, 0, 56, -101, 113)
        .copyInto(bytes, 44)
    }
    putAscii(bytes, dataHeaderOffset, "data")
    putInt(bytes, dataHeaderOffset + 4, dataSize)
    var sampleOffset = dataOffset
    for (frame in frames) {
      for (sample in frame) {
        bytes[sampleOffset] = sample.toByte()
        bytes[sampleOffset + 1] = (sample ushr 8).toByte()
        bytes[sampleOffset + 2] = (sample ushr 16).toByte()
        sampleOffset += 3
      }
    }
    return bytes
  }

  private fun createExtensibleFloat32Wav(): ByteArray {
    val frames = arrayOf(floatArrayOf(0.25f, -0.25f), floatArrayOf(0.5f, 0.25f))
    val blockAlign = 8
    val dataSize = frames.size * blockAlign
    val dataHeaderOffset = 60
    val dataOffset = dataHeaderOffset + 8
    val bytes = ByteArray(dataOffset + dataSize)
    putAscii(bytes, 0, "RIFF")
    putInt(bytes, 4, bytes.size - 8)
    putAscii(bytes, 8, "WAVE")
    putAscii(bytes, 12, "fmt ")
    putInt(bytes, 16, 40)
    putShort(bytes, 20, 0xFFFE)
    putShort(bytes, 22, 2)
    putInt(bytes, 24, 8_000)
    putInt(bytes, 28, 8_000 * blockAlign)
    putShort(bytes, 32, blockAlign)
    putShort(bytes, 34, 32)
    putShort(bytes, 36, 22)
    putShort(bytes, 38, 32)
    putInt(bytes, 40, 3)
    byteArrayOf(3, 0, 0, 0, 0, 0, 16, 0, -128, 0, 0, -86, 0, 56, -101, 113)
      .copyInto(bytes, 44)
    putAscii(bytes, dataHeaderOffset, "data")
    putInt(bytes, dataHeaderOffset + 4, dataSize)
    var sampleOffset = dataOffset
    for (frame in frames) {
      for (sample in frame) {
        putInt(bytes, sampleOffset, sample.toBits())
        sampleOffset += 4
      }
    }
    return bytes
  }

  private fun createExtensiblePcm32Valid24Wav(): ByteArray {
    val dataHeaderOffset = 60
    val dataOffset = dataHeaderOffset + 8
    val dataSize = 4
    val bytes = ByteArray(dataOffset + dataSize)
    putAscii(bytes, 0, "RIFF")
    putInt(bytes, 4, bytes.size - 8)
    putAscii(bytes, 8, "WAVE")
    putAscii(bytes, 12, "fmt ")
    putInt(bytes, 16, 40)
    putShort(bytes, 20, 0xFFFE)
    putShort(bytes, 22, 1)
    putInt(bytes, 24, 8_000)
    putInt(bytes, 28, 32_000)
    putShort(bytes, 32, 4)
    putShort(bytes, 34, 32)
    putShort(bytes, 36, 22)
    putShort(bytes, 38, 24)
    putInt(bytes, 40, 4)
    byteArrayOf(1, 0, 0, 0, 0, 0, 16, 0, -128, 0, 0, -86, 0, 56, -101, 113)
      .copyInto(bytes, 44)
    putAscii(bytes, dataHeaderOffset, "data")
    putInt(bytes, dataHeaderOffset + 4, dataSize)
    putInt(bytes, dataOffset, 0x2000_0000)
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
