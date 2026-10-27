package com.shaku.hero.data

import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertTrue

class JvmPrintedScoreOcrTest {
  @Test
  fun loadsBundledEngineAndModelForAnImage() {
    val image = BufferedImage(160, 160, BufferedImage.TYPE_INT_RGB)
    val imageBytes =
      ByteArrayOutputStream().use { output ->
        ImageIO.write(image, "png", output)
        output.toByteArray()
      }

    assertTrue(JvmPrintedScoreOcr().recognize(imageBytes).isEmpty())
  }
}
