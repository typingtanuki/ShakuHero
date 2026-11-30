package com.shaku.hero.audio

import com.shaku.hero.data.AudioResourceLimits
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AnnotationPcmPlaybackTest {
  @Test
  fun boundedReaderUsesExactFrameLengthAndGrowsForUnknownLength() {
    val format = AudioFormat(8_000f, 8, 1, false, false)
    val bytes = ByteArray(12_345) { it.toByte() }
    val exact =
      AudioInputStream(ByteArrayInputStream(bytes), format, bytes.size.toLong()).use {
        readAnnotationPcm(it)
      }
    val unknown =
      AudioInputStream(ByteArrayInputStream(bytes), format, AudioSystem.NOT_SPECIFIED.toLong()).use {
        readAnnotationPcm(it)
      }

    assertContentEquals(bytes, exact)
    assertContentEquals(bytes, unknown)
  }

  @Test
  fun boundedReaderRejectsDeclaredAudioOverBudgetBeforeReading() {
    val format = AudioFormat(8_000f, 8, 1, false, false)
    val stream =
      AudioInputStream(
        ByteArrayInputStream(byteArrayOf()),
        format,
        AudioResourceLimits.MAX_DECODED_AUDIO_BUFFER_BYTES + 1,
      )
    assertFailsWith<IllegalArgumentException> {
      stream.use { readAnnotationPcm(it) }
    }
  }

  @Test
  fun directReadInterpolatesFractionalStartWithoutMixingStereoChannelsOrReadingPastEnd() {
    val source = littleEndian(ByteArray(16))
    for (level in 0..3_000 step 1_000) {
      source.putShort(level.toShort())
      source.putShort((-level).toShort())
    }
    val pcm = source.array()
    val output = ByteArray(32)

    val renderedSize = renderAnnotationPcm(pcm, output, frameSize = 4, startFrame = 1.5, frameLimit = 8)

    assertEquals(listOf(1_500, -1_500, 2_500, -2_500, 3_000, -3_000), samples(output, renderedSize))
  }

  @Test
  fun timeStretchPreservesTonePitchAndScalesDuration() {
    val sampleRate = 8_000
    val sourceFrameCount = 4_000
    val pcm = ByteArray(sourceFrameCount * Short.SIZE_BYTES)
    val source = littleEndian(pcm)
    for (frame in 0 until sourceFrameCount) {
      val phase = 2.0 * PI * 440.0 * frame / sampleRate
      source.putShort((sin(phase) * 12_000).roundToInt().toShort())
    }

    for (speed in listOf(0.5, 1.5)) {
      val outputFrameCount = ceil(sourceFrameCount / speed).toInt()
      val output = ByteArray(outputFrameCount * Short.SIZE_BYTES)
      val stretcher = PcmTimeStretcher(pcm, frameSize = Short.SIZE_BYTES, sampleRate = sampleRate.toFloat())
      stretcher.reset(startFrame = 0.0, speed = speed)

      val chunkSize = sampleRate / 100
      val chunk = ByteArray(chunkSize * Short.SIZE_BYTES)
      var writtenFrames = 0
      while (writtenFrames < outputFrameCount) {
        val frameLimit = minOf(chunkSize, outputFrameCount - writtenFrames)
        val bytes = stretcher.render(chunk, frameLimit)
        assertTrue(bytes > 0)
        chunk.copyInto(output, destinationOffset = writtenFrames * Short.SIZE_BYTES, endIndex = bytes)
        writtenFrames += bytes / Short.SIZE_BYTES
      }
      assertEquals(outputFrameCount, writtenFrames)
      val estimatedFrequency = estimateFrequency(samples(output, output.size), sampleRate)
      assertTrue(abs(estimatedFrequency - 440.0) < 8.0, "Expected about 440 Hz, got $estimatedFrequency Hz at $speed×")
    }
  }

  @Test
  fun shortClipUsesTimeStretchInsteadOfTruncatingAtTheFirstHop() {
    val sampleRate = 8_000
    val sourceFrameCount = 100
    val source = littleEndian(ByteArray(sourceFrameCount * Short.SIZE_BYTES))
    for (frame in 0 until sourceFrameCount) {
      source.putShort((frame * 100).toShort())
    }
    val speed = 1.5
    val outputFrameCount = ceil(sourceFrameCount / speed).toInt()
    val output = ByteArray(outputFrameCount * Short.SIZE_BYTES)
    val stretcher = PcmTimeStretcher(source.array(), Short.SIZE_BYTES, sampleRate.toFloat())
    stretcher.reset(startFrame = 0.0, speed = speed)

    val renderedSize = stretcher.render(output, outputFrameCount)

    assertEquals(output.size, renderedSize)
    assertTrue(samples(output, renderedSize).last() > 7_000, "Expected compressed playback to reach the clip's end")
  }

  private fun littleEndian(bytes: ByteArray): ByteBuffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

  private fun samples(
    bytes: ByteArray,
    size: Int,
  ): List<Int> {
    val buffer = littleEndian(bytes)
    return List(size / 2) { buffer.getShort().toInt() }
  }

  private fun estimateFrequency(
    samples: List<Int>,
    sampleRate: Int,
  ): Double {
    val start = sampleRate / 50
    val end = samples.size - start
    var crossings = 0
    var previous = samples[start]
    for (index in start + 1 until end) {
      val current = samples[index]
      if (previous <= 0 && current > 0) crossings++
      previous = current
    }
    return crossings * sampleRate.toDouble() / (end - start)
  }
}
