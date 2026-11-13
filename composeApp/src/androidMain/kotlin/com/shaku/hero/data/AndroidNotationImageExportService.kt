package com.shaku.hero.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class AndroidNotationImageExportService(
  private val context: Context,
) : NotationImageExportService {
  override suspend fun exportPng(
    title: String,
    width: Int,
    height: Int,
    argbPixels: IntArray,
  ): Boolean {
    require(width > 0 && height > 0) { "Image dimensions must be positive." }
    require(argbPixels.size == width * height) { "Pixel count does not match image dimensions." }

    val imageUri =
      withContext(Dispatchers.IO) {
        val imageDirectory = File(context.cacheDir, "notation-images")
        if (!imageDirectory.exists() && !imageDirectory.mkdirs()) {
          error("Could not create the notation image cache directory.")
        }
        val imageFile = File(imageDirectory, "${safeFileName(title)}.png")
        val bitmap = Bitmap.createBitmap(argbPixels, width, height, Bitmap.Config.ARGB_8888)
        imageFile.outputStream().use { output ->
          check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) { "Could not encode the notation image." }
        }
        FileProvider.getUriForFile(context, "${context.packageName}.notation-export", imageFile)
      }

    val sendIntent =
      Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, imageUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    context.startActivity(
      Intent
        .createChooser(sendIntent, "Share notation image")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
    return true
  }
}

private fun safeFileName(title: String): String =
  title
    .lowercase()
    .replace(Regex("[^a-z0-9]+"), "-")
    .trim('-')
    .ifBlank { "notation" }
