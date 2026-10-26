package com.shaku.hero.data

interface MidiResourceReader {
  companion object {
    const val MAX_FILE_SIZE_BYTES = 32 * 1024 * 1024
  }

  fun getMidiFilesFromResources(): List<String>

  fun readFileAsBytes(filePath: String): ByteArray
}
