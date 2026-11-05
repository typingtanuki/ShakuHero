package com.shaku.hero.cli

import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RenderNotationPngCliTest {
  @Test
  fun rendersNotationUsingSelectedPatternIntoReadablePng() {
    val directory = Files.createTempDirectory("notation-png-").toFile()
    try {
      val notationFile = File(directory, "song.txt").apply { writeText("ロ|0|") }
      val outputFile = File(directory, "score.png")

      val result =
        RenderNotationPngCli.run(
          arrayOf(notationFile.absolutePath, "Kinko", "--output", outputFile.absolutePath),
        )

      assertTrue(result == 0)
      assertTrue(outputFile.isFile)
      val image: BufferedImage? = ImageIO.read(outputFile)
      assertNotNull(image)
      assertTrue(image.width > 0 && image.height > 0)
      assertTrue((0 until image.width).any { x -> (0 until image.height).any { y -> image.getRGB(x, y) != -1 } })
    } finally {
      directory.deleteRecursively()
    }
  }

  @Test
  fun rejectsUnsupportedPatternWithoutCreatingOutput() {
    val directory = Files.createTempDirectory("notation-png-invalid-").toFile()
    try {
      val notationFile = File(directory, "song.txt").apply { writeText("ロ|0|") }
      val outputFile = File(directory, "score.png")

      val result =
        RenderNotationPngCli.run(
          arrayOf(notationFile.absolutePath, "unsupported", "--output", outputFile.absolutePath),
        )

      assertTrue(result != 0)
      assertFalse(outputFile.exists())
    } finally {
      directory.deleteRecursively()
    }
  }
}
