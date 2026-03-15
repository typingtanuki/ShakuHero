package com.shaku.hero.data

interface MidiResourceReader {
  fun getMidiFilesFromResources(): List<String>

  fun readFileAsBytes(filePath: String): ByteArray
}
