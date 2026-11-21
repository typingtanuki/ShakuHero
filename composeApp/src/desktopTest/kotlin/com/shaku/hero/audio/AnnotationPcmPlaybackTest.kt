package com.shaku.hero.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertEquals

class AnnotationPcmPlaybackTest {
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
