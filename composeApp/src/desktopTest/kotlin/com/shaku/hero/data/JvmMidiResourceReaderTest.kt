package com.shaku.hero.data

import java.io.File
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class JvmMidiResourceReaderTest {
  @Test
  fun rejectsMidiFilesOverTheSizeLimit() {
    val file = File.createTempFile("oversized-midi", ".mid")
    try {
      file.outputStream().use { stream ->
        stream.channel.truncate(MidiResourceReader.MAX_FILE_SIZE_BYTES.toLong() + 1)
        stream.channel.position(MidiResourceReader.MAX_FILE_SIZE_BYTES.toLong())
        stream.write(0)
      }
      assertFailsWith<IOException> {
        JvmMidiResourceReader().readFileAsBytes(file.absolutePath)
      }
    } finally {
      file.delete()
    }
  }

  @Test
  fun acceptsMidiFilesAtTheSizeLimit() {
    val file = File.createTempFile("bounded-midi", ".mid")
    try {
      file.outputStream().use { stream ->
        stream.channel.position(MidiResourceReader.MAX_FILE_SIZE_BYTES.toLong() - 1)
        stream.write(0)
      }
      assertEquals(MidiResourceReader.MAX_FILE_SIZE_BYTES, JvmMidiResourceReader().readFileAsBytes(file.absolutePath).size)
    } finally {
      file.delete()
    }
  }
}
