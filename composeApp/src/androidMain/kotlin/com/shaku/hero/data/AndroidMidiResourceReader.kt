package com.shaku.hero.data

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException

class AndroidMidiResourceReader(
  private val context: Context,
) : MidiResourceReader {
  override fun getMidiFilesFromResources(): List<String> =
    try {
      val assetManager = context.assets
      assetManager.list("midi")?.filter { it.endsWith(".mid") }?.map {
        it.removeSuffix(".mid")
      } ?: emptyList()
    } catch (e: IOException) {
      println("Error listing MIDI files from assets: ${e.message}")
      emptyList()
    }

  override fun readFileAsBytes(filePath: String): ByteArray {
    try {
      if (filePath.startsWith("content://")) {
        return context.contentResolver.openInputStream(Uri.parse(filePath))?.use { it.readBounded() }
          ?: throw IOException("Unable to open MIDI content URI")
      }
      return try {
        context.assets.open("midi/$filePath").use { it.readBounded() }
      } catch (assetError: IOException) {
        context.classLoader.getResourceAsStream("midi/$filePath")?.use { it.readBounded() } ?: throw assetError
      }
    } catch (e: IOException) {
      throw Exception("Failed to read MIDI file: ${e.message}")
    }
  }

  private fun java.io.InputStream.readBounded(): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    var total = 0
    while (true) {
      val count = read(buffer)
      if (count < 0) return output.toByteArray()
      total += count
      if (total > MidiResourceReader.MAX_FILE_SIZE_BYTES) {
        throw IOException("MIDI file exceeds the 32 MiB size limit")
      }
      output.write(buffer, 0, count)
    }
  }
}
