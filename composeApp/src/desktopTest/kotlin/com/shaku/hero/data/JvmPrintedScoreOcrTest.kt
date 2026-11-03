package com.shaku.hero.data

import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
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

  @Test
  fun exportsKumoijishiImageNotationAsKinkoText() {
    val recognizedText = JvmPrintedScoreOcr().recognize(File("../media/shakuhachi-kumoijishi-taniguchi.jpg").readBytes())
    val draft = PrintedScoreNotationParser.parseKinkoVertical(recognizedText)
    val notation =
      SongNotationParser.toNotationString(
        draft.candidates.map { it.note },
        songName = null,
      )

    println("Kumoi Jishi notation export from parsed notes:\n${notation.ifBlank { "<no parsed notes>" }}")
    println("Raw OCR text for review:\n${draft.notationText}")
    println("Unrecognized OCR text: ${draft.unrecognizedText.joinToString()}")
  }

  @Test
  fun exportsAkitaSugagakiFirstPageAsKinkoText() {
    val recognizedText =
      JvmPrintedScoreOcr().recognize(File("../media/shakuhachi-akita-sugagaki-mujuan-page1.png").readBytes())
    val draft = PrintedScoreNotationParser.parseKinkoVertical(recognizedText)
    val notation =
      SongNotationParser.toNotationString(
        draft.candidates.map { it.note },
        songName = null,
      )
    assertEquals("乙ロロ--ロ---ロロロ--ロ-", notation)

    println("Akita Sugagaki notation export from parsed notes:\n${notation.ifBlank { "<no parsed notes>" }}")
    println("Raw OCR text for review:\n${draft.notationText}")
    println("Unrecognized OCR text: ${draft.unrecognizedText.joinToString()}")
  }
}
