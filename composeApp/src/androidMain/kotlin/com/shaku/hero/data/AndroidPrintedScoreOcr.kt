package com.shaku.hero.data

import android.content.Context
import android.graphics.BitmapFactory
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.security.DigestInputStream
import java.security.MessageDigest

class AndroidPrintedScoreOcr(
  context: Context,
) : PrintedScoreOcr {
  private val api: TessBaseAPI by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
    TessBaseAPI().apply {
      check(init(installModel(context), LANGUAGE, TessBaseAPI.OEM_LSTM_ONLY)) {
        recycle()
        "Unable to initialize bundled Japanese vertical Tesseract model"
      }
      pageSegMode = TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK_VERT_TEXT
    }
  }

  @Synchronized
  override fun recognize(imageBytes: ByteArray): List<RecognizedScoreText> {
    val bitmap = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size) ?: return emptyList()
    try {
      api.setImage(bitmap)
      if (api.getUTF8Text().isNullOrBlank()) return emptyList()
      val iterator = api.resultIterator ?: return emptyList()
      val symbols = mutableListOf<RecognizedScoreText>()
      try {
        val level = TessBaseAPI.PageIteratorLevel.RIL_SYMBOL
        do {
          val text = iterator.getUTF8Text(level)?.trim().orEmpty()
          val bounds = iterator.getBoundingBox(level)
          if (text.isNotEmpty() && bounds.size >= 4) {
            symbols +=
              RecognizedScoreText(
                text = text,
                confidence = (iterator.confidence(level) / 100f).coerceIn(0f, 1f),
                left = bounds[0],
                top = bounds[1],
                width = bounds[2] - bounds[0],
                height = bounds[3] - bounds[1],
              )
          }
        } while (iterator.next(level))
      } finally {
        iterator.delete()
      }
      return symbols
    } finally {
      bitmap.recycle()
      api.clear()
    }
  }

  private fun installModel(context: Context): String {
    val directory = File(context.filesDir, "tesseract")
    val tessData = File(directory, "tessdata")
    val model = File(tessData, "$LANGUAGE.traineddata")
    if (!model.isFile || model.length() != MODEL_SIZE || model.sha256() != MODEL_SHA256) {
      check(tessData.mkdirs() || tessData.isDirectory) { "Unable to create Tesseract data directory" }
      val temporary = File(tessData, "$LANGUAGE.traineddata.tmp")
      try {
        val stream = context.assets.open(MODEL_RESOURCE)
        val digest = MessageDigest.getInstance("SHA-256")
        stream.use { input ->
          temporary.outputStream().use { output ->
            DigestInputStream(input, digest).use { it.copyTo(output) }
          }
        }
        check(temporary.length() == MODEL_SIZE && digest.digest().toHex() == MODEL_SHA256) {
          "Bundled Tesseract model failed its integrity check"
        }
        check(temporary.renameTo(model)) { "Unable to install bundled Tesseract model" }
      } finally {
        temporary.delete()
      }
    }
    return "${directory.absolutePath}${File.separator}"
  }

  private companion object {
    const val LANGUAGE = "jpn_vert"
    const val MODEL_RESOURCE = "tessdata/jpn_vert.traineddata"
    const val MODEL_SIZE = 3_037_480L
    const val MODEL_SHA256 = "bf1e2640954691797e2dc14f38533e601b59ee37958698ae0f0b81dc6f09c71b"

    fun ByteArray.toHex(): String = joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }

    fun File.sha256(): String {
      val digest = MessageDigest.getInstance("SHA-256")
      inputStream().use { input ->
        val buffer = ByteArray(8192)
        while (true) {
          val count = input.read(buffer)
          if (count < 0) break
          digest.update(buffer, 0, count)
        }
      }
      return digest.digest().toHex()
    }
  }
}
