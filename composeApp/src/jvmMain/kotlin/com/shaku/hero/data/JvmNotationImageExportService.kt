package com.shaku.hero.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

class JvmNotationImageExportService : NotationImageExportService {
  override suspend fun exportPng(
    title: String,
    width: Int,
    height: Int,
    argbPixels: IntArray,
  ): Boolean {
    val chooser =
      JFileChooser().apply {
        dialogTitle = "Export notation image"
        selectedFile = File("${safeFileName(title)}.png")
        fileFilter = FileNameExtensionFilter("PNG image", "png")
      }
    if (chooser.showSaveDialog(null) != JFileChooser.APPROVE_OPTION) return false

    val outputFile =
      chooser.selectedFile.let { file ->
        if (file.extension.equals("png", ignoreCase = true)) file else File(file.parentFile, "${file.name}.png")
      }
    val pngBytes = encodeNotationPng(width, height, argbPixels)
    withContext(Dispatchers.IO) {
      outputFile.writeBytes(pngBytes)
    }
    return true
  }
}

internal fun encodeNotationPng(
  width: Int,
  height: Int,
  argbPixels: IntArray,
): ByteArray {
  require(width > 0 && height > 0) { "Image dimensions must be positive." }
  require(argbPixels.size == width * height) { "Pixel count does not match image dimensions." }
  val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
  image.setRGB(0, 0, width, height, argbPixels, 0, width)
  return ByteArrayOutputStream().use { output ->
    check(ImageIO.write(image, "png", output)) { "No PNG image writer is available." }
    output.toByteArray()
  }
}

private fun safeFileName(title: String): String =
  title
    .lowercase()
    .replace(Regex("[^a-z0-9]+"), "-")
    .trim('-')
    .ifBlank { "notation" }
