package com.shaku.hero.data

import android.content.Context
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
      val assetManager = context.assets
      return assetManager.open("midi/$filePath").readBytes()
    } catch (e: IOException) {
      throw Exception("Failed to read MIDI file from assets: ${e.message}")
    }
  }
}
