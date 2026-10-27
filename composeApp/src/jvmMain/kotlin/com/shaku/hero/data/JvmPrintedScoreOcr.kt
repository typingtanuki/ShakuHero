package com.shaku.hero.data

import org.bytedeco.javacpp.BytePointer
import org.bytedeco.javacpp.IntPointer
import org.bytedeco.leptonica.global.leptonica.pixReadMem
import org.bytedeco.tesseract.TessBaseAPI
import org.bytedeco.tesseract.global.tesseract.OEM_LSTM_ONLY
import org.bytedeco.tesseract.global.tesseract.PSM_SINGLE_BLOCK_VERT_TEXT
import org.bytedeco.tesseract.global.tesseract.RIL_SYMBOL
import java.io.File
import java.nio.file.Files
import java.security.DigestInputStream
import java.security.MessageDigest

class JvmPrintedScoreOcr : PrintedScoreOcr {
  private val tessDataPath: String by lazy(LazyThreadSafetyMode.SYNCHRONIZED, ::installModel)

  @Synchronized
  override fun recognize(imageBytes: ByteArray): List<RecognizedScoreText> {
    if (imageBytes.isEmpty()) return emptyList()
    val modelPath = tessDataPath
    val api = TessBaseAPI()
    try {
      check(api.Init(modelPath, LANGUAGE, OEM_LSTM_ONLY) == 0) { "Unable to initialize bundled Japanese vertical Tesseract model" }
      api.SetPageSegMode(PSM_SINGLE_BLOCK_VERT_TEXT)
      val imageBytesPointer = BytePointer(*imageBytes)
      val image =
        try {
          pixReadMem(imageBytesPointer, imageBytes.size.toLong())
        } finally {
          imageBytesPointer.close()
        } ?: return emptyList()
      try {
        api.SetImage(image)
        val pageText = api.GetUTF8Text() ?: return emptyList()
        val hasText =
          try {
            pageText.getString().isNotBlank()
          } finally {
            pageText.close()
          }
        if (!hasText) return emptyList()
        val iterator = api.GetIterator() ?: return emptyList()
        try {
          iterator.Begin()
          val symbols = mutableListOf<RecognizedScoreText>()
          val left = IntPointer(1)
          val top = IntPointer(1)
          val right = IntPointer(1)
          val bottom = IntPointer(1)
          try {
            do {
              val textPointer = iterator.GetUTF8Text(RIL_SYMBOL)
              val text =
                try {
                  textPointer?.getString()?.trim().orEmpty()
                } finally {
                  textPointer?.close()
                }
              if (text.isNotEmpty() && iterator.BoundingBox(RIL_SYMBOL, left, top, right, bottom)) {
                symbols +=
                  RecognizedScoreText(
                    text = text,
                    confidence = (iterator.Confidence(RIL_SYMBOL) / 100f).coerceIn(0f, 1f),
                    left = left.get(),
                    top = top.get(),
                    width = right.get() - left.get(),
                    height = bottom.get() - top.get(),
                  )
              }
            } while (iterator.Next(RIL_SYMBOL))
          } finally {
            left.close()
            top.close()
            right.close()
            bottom.close()
          }
          return symbols
        } finally {
          iterator.close()
        }
      } finally {
        image.close()
      }
    } finally {
      api.close()
    }
  }

  private fun installModel(): String {
    val dataDirectory = Files.createTempDirectory("shaku-hero-tesseract-").toFile()
    val tessData = File(dataDirectory, "tessdata")
    check(tessData.mkdirs()) { "Unable to create Tesseract data directory" }
    val modelFile = File(tessData, "$LANGUAGE.traineddata")
    val stream =
      checkNotNull(javaClass.classLoader?.getResourceAsStream(MODEL_RESOURCE)) {
        "Bundled Tesseract model is missing: $MODEL_RESOURCE"
      }
    val digest = MessageDigest.getInstance("SHA-256")
    stream.use { input ->
      modelFile.outputStream().use { output ->
        DigestInputStream(input, digest).use { it.copyTo(output) }
      }
    }
    check(modelFile.length() == MODEL_SIZE && digest.digest().toHex() == MODEL_SHA256) {
      "Bundled Tesseract model failed its integrity check"
    }
    dataDirectory.deleteOnExit()
    tessData.deleteOnExit()
    modelFile.deleteOnExit()
    return tessData.absolutePath
  }

  private companion object {
    const val LANGUAGE = "jpn_vert"
    const val MODEL_RESOURCE = "tessdata/jpn_vert.traineddata"
    const val MODEL_SIZE = 3_037_480L
    const val MODEL_SHA256 = "bf1e2640954691797e2dc14f38533e601b59ee37958698ae0f0b81dc6f09c71b"

    fun ByteArray.toHex(): String = joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
  }
}
