package com.shaku.hero.data

import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals

class JvmNotationImageExportServiceTest {
  @Test
  fun encodedPngPreservesDimensionsAndPixelColors() {
    val expectedPixels = intArrayOf(0xffff0000.toInt(), 0xff00ff00.toInt())

    val encoded = encodeNotationPng(2, 1, expectedPixels)
    val decoded = ImageIO.read(ByteArrayInputStream(encoded))

    assertEquals(2, decoded.width)
    assertEquals(1, decoded.height)
    assertEquals(expectedPixels[0], decoded.getRGB(0, 0))
    assertEquals(expectedPixels[1], decoded.getRGB(1, 0))
  }
}
