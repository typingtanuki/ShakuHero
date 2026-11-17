package com.shaku.hero.data

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AndroidMidiExportService(
  private val context: Context,
) : MidiExportService {
  override suspend fun saveMidi(
    title: String,
    midiBytes: ByteArray,
  ): Boolean {
    require(midiBytes.isNotEmpty()) { "MIDI file is empty." }
    withContext(Dispatchers.IO) {
      val values =
        ContentValues().apply {
          put(MediaStore.Audio.Media.DISPLAY_NAME, "${safeMidiFileName(title)}.mid")
          put(MediaStore.Audio.Media.MIME_TYPE, "audio/midi")
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/Shaku Hero")
            put(MediaStore.Audio.Media.IS_PENDING, 1)
          }
        }
      val resolver = context.contentResolver
      val midiUri =
        resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
          ?: error("Could not create the MIDI file in Music/Shaku Hero.")
      try {
        val output = resolver.openOutputStream(midiUri) ?: error("Could not open the MIDI file for writing.")
        output.use { it.write(midiBytes) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          val readyValues = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
          check(resolver.update(midiUri, readyValues, null, null) == 1) { "Could not publish the MIDI file." }
        }
      } catch (exception: Exception) {
        resolver.delete(midiUri, null, null)
        throw exception
      }
    }
    return true
  }
}

private fun safeMidiFileName(title: String): String =
  title
    .lowercase()
    .replace(Regex("[^a-z0-9]+"), "-")
    .trim('-')
    .ifBlank { "song" }
