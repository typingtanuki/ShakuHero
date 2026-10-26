package com.shaku.hero.data

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Paths
import java.util.jar.JarFile

class JvmMidiResourceReader : MidiResourceReader {
  override fun getMidiFilesFromResources(): List<String> {
    val midiFiles = mutableListOf<String>()
    try {
      val classLoader = JvmMidiResourceReader::class.java.classLoader
      val resourceUrl = classLoader.getResource("midi/")

      if (resourceUrl != null) {
        val protocol = resourceUrl.protocol
        if ("file" == protocol) {
          val resourcePath = Paths.get(resourceUrl.toURI())
          if (Files.exists(resourcePath)) {
            Files.list(resourcePath).use { paths ->
              paths.forEach { path ->
                if (path.toString().endsWith(".mid")) {
                  val fileName = path.fileName.toString()
                  midiFiles.add(fileName.removeSuffix(".mid"))
                }
              }
            }
          }
        } else if ("jar" == protocol) {
          val prefix = "midi/"
          val resourceStream = classLoader.getResources(prefix)
          while (resourceStream.hasMoreElements()) {
            val url = resourceStream.nextElement()
            if ("jar" == url.protocol) {
              val jarPath = url.path.substring(5, url.path.indexOf("!/"))
              val jarFile = File(jarPath)
              try {
                JarFile(jarFile).use { jar ->
                  val entries = jar.entries()
                  while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (!entry.isDirectory && entry.name.startsWith(prefix) && entry.name.endsWith(".mid")) {
                      val fileName = entry.name.substring(prefix.length)
                      midiFiles.add(fileName.removeSuffix(".mid"))
                    }
                  }
                }
              } catch (e: Exception) {
                println("Error reading JAR entries: ${e.message}")
              }
            }
          }
        }
      }
    } catch (e: Exception) {
      println("Error reading MIDI resources: ${e.message}")
    }
    return midiFiles
  }

  override fun readFileAsBytes(filePath: String): ByteArray {
    val resourcePath = "midi/$filePath"
    val resourceStream =
      JvmMidiResourceReader::class.java.getResourceAsStream("/$resourcePath")
        ?: JvmMidiResourceReader::class.java.getResourceAsStream(resourcePath)

    if (resourceStream != null) {
      return resourceStream.use { it.readBounded() }
    }

    // Fallback search logic similar to original MidiParser.jvm.kt
    val searchPaths =
      listOf(
        File(filePath),
        File("src/commonMain/resources/midi/", filePath),
        File("build/resources/main/midi/", filePath),
      )

    for (file in searchPaths) {
      if (file.exists()) return file.inputStream().use { it.readBounded() }
    }

    throw Exception("MIDI file not found: $filePath")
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
