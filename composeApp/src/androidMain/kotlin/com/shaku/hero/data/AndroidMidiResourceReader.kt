package com.shaku.hero.data

import android.content.Context
import android.net.Uri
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
        return context.contentResolver.openInputStream(Uri.parse(filePath))?.use { it.readBytes() }
          ?: throw IOException("Unable to open MIDI content URI")
      }
      return context.assets.open("midi/$filePath").use { it.readBytes() }
    } catch (e: IOException) {
      throw Exception("Failed to read MIDI file: ${e.message}")
    }
  }
}
