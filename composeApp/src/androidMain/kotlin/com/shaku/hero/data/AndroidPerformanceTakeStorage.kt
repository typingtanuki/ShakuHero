package com.shaku.hero.data

import android.content.Context
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

class AndroidPerformanceTakeStorage(
  context: Context,
) : PerformanceTakeStorage {
  private val directory = File(context.filesDir, "performance-takes")

  override fun load(songId: String): PerformanceTake? = read(fileFor(songId), songId)

  override fun save(take: PerformanceTake) {
    require(take.sampleRate in MIN_SAMPLE_RATE..MAX_SAMPLE_RATE && take.samples.isNotEmpty())
    require(take.startNoteIndex >= 0 && take.startNoteProgress in 0f..1f)
    if (!directory.exists() && !directory.mkdirs()) error("Could not create local performance-take storage.")
    val destination = fileFor(take.songId)
    val temporary = File(directory, "${destination.name}.tmp")
    try {
      DataOutputStream(BufferedOutputStream(FileOutputStream(temporary))).use { output ->
        output.writeInt(FORMAT_MAGIC)
        output.writeInt(take.sampleRate)
        output.writeInt(take.startNoteIndex)
        output.writeFloat(take.startNoteProgress)
        output.writeInt(take.samples.size)
        for (sample in take.samples) output.writeShort(sample.toInt())
      }
      if (!temporary.renameTo(destination)) error("Could not finish saving the performance take.")
    } catch (error: Exception) {
      temporary.delete()
      throw error
    }
  }

  override fun delete(songId: String) {
    val file = fileFor(songId)
    if (file.exists() && !file.delete()) error("Could not delete the performance take.")
  }

  private fun read(
    file: File,
    songId: String,
  ): PerformanceTake? =
    runCatching {
      DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
        require(input.readInt() == FORMAT_MAGIC)
        val sampleRate = input.readInt()
        val startNoteIndex = input.readInt()
        val startNoteProgress = input.readFloat()
        val count = input.readInt()
        require(sampleRate in MIN_SAMPLE_RATE..MAX_SAMPLE_RATE)
        require(startNoteIndex >= 0 && startNoteProgress in 0f..1f)
        require(count in 1..sampleRate * 5 * 60)
        val samples = ShortArray(count) { input.readShort() }
        require(input.read() == -1)
        PerformanceTake(songId, sampleRate, startNoteIndex, startNoteProgress, samples)
      }
    }.getOrNull()

  private fun fileFor(songId: String): File = File(directory, "${songId.encodePerformanceTakeFileName()}$EXTENSION")

  private companion object {
    const val FORMAT_MAGIC = 0x53485431
    const val EXTENSION = ".take"
    const val MIN_SAMPLE_RATE = 8000
    const val MAX_SAMPLE_RATE = 96000
  }
}
