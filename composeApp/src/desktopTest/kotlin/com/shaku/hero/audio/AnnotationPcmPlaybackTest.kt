package com.shaku.hero.audio

import com.shaku.hero.data.AudioResourceLimits
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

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
  fun resamplesStereoWithoutMixingChannelsOrReadingPastEnd() {
    val source = littleEndian(ByteArray(16))
    for (level in 0..3_000 step 1_000) {
      source.putShort(level.toShort())
      source.putShort((-level).toShort())
    }
    val pcm = source.array()
    val output = ByteArray(32)

    val slowSize = renderAnnotationPcm(pcm, output, frameSize = 4, startFrame = 1.0, speed = 0.5, frameLimit = 8)
    assertEquals(
      listOf(1_000, -1_000, 1_500, -1_500, 2_000, -2_000, 2_500, -2_500, 3_000, -3_000, 3_000, -3_000),
      samples(output, slowSize),
    )

    val fastSize = renderAnnotationPcm(pcm, output, frameSize = 4, startFrame = 0.0, speed = 1.5, frameLimit = 8)
    assertEquals(listOf(0, 0, 1_500, -1_500, 3_000, -3_000), samples(output, fastSize))
  }

  private fun littleEndian(bytes: ByteArray): ByteBuffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

  private fun samples(
    bytes: ByteArray,
    size: Int,
  ): List<Int> {
    val buffer = littleEndian(bytes)
    return List(size / 2) { buffer.getShort().toInt() }
  }
}
