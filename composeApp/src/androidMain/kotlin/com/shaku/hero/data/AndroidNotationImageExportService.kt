package com.shaku.hero.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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

    withContext(Dispatchers.IO) {
      val values =
        ContentValues().apply {
          put(MediaStore.Images.Media.DISPLAY_NAME, "${safeFileName(title)}.png")
          put(MediaStore.Images.Media.MIME_TYPE, "image/png")
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Shaku Hero")
            put(MediaStore.Images.Media.IS_PENDING, 1)
          }
        }
      val resolver = context.contentResolver
      val imageUri =
        resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
          ?: error("Could not create a gallery image.")

      try {
        val bitmap = Bitmap.createBitmap(argbPixels, width, height, Bitmap.Config.ARGB_8888)
        try {
          val output =
            resolver.openOutputStream(imageUri)
              ?: error("Could not open the gallery image for writing.")
          output.use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "Could not encode the notation image." }
          }
        } finally {
          bitmap.recycle()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          val readyValues = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
          check(resolver.update(imageUri, readyValues, null, null) == 1) {
            "Could not publish the gallery image."
          }
        }
      } catch (exception: Exception) {
        resolver.delete(imageUri, null, null)
        throw exception
      }
    }
    return true
  }
}

private fun safeFileName(title: String): String =
  title
    .lowercase()
    .replace(Regex("[^a-z0-9]+"), "-")
    .trim('-')
    .ifBlank { "notation" }
