package com.shaku.hero.data

import android.content.ContentUris
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.graphics.get
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidNotationImageExportServiceTest {
  @Test
  @SdkSuppress(minSdkVersion = Build.VERSION_CODES.Q)
  fun writesPngToPicturesGallery() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val resolver = context.contentResolver
    val title = "Gallery Export ${System.currentTimeMillis()}"
    val displayName = "${title.lowercase().replace(' ', '-')}.png"
    val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    var savedUri: Uri? = null

    try {
      val exported =
        runBlocking {
          AndroidNotationImageExportService(context).exportPng(
            title,
            2,
            1,
            intArrayOf(Color.RED, Color.GREEN),
          )
        }
      assertTrue(exported)

      resolver
        .query(
          collection,
          arrayOf(MediaStore.Images.Media._ID),
          "${MediaStore.Images.Media.DISPLAY_NAME} = ?",
          arrayOf(displayName),
          null,
        )?.use { cursor ->
          if (cursor.moveToFirst()) {
            savedUri = ContentUris.withAppendedId(collection, cursor.getLong(0))
          }
        }
      val imageUri = requireNotNull(savedUri) { "The exported image was not visible in the gallery." }

      resolver
        .query(
          imageUri,
          arrayOf(MediaStore.Images.Media.RELATIVE_PATH),
          null,
          null,
          null,
        )?.use { cursor ->
          assertTrue(cursor.moveToFirst())
          assertEquals("${Environment.DIRECTORY_PICTURES}/ShakuHero/", cursor.getString(0))
        }

      val savedBitmap =
        requireNotNull(resolver.openInputStream(imageUri)?.use { stream -> BitmapFactory.decodeStream(stream) })
      try {
        assertEquals(2, savedBitmap.width)
        assertEquals(1, savedBitmap.height)
        assertEquals(Color.RED, savedBitmap[0, 0])
        assertEquals(Color.GREEN, savedBitmap[1, 0])
      } finally {
        savedBitmap.recycle()
      }
    } finally {
      savedUri?.let { uri -> resolver.delete(uri, null, null) }
    }
  }
}
