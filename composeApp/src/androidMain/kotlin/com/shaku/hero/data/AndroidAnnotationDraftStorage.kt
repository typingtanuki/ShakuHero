package com.shaku.hero.data

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.random.Random

class AndroidAnnotationDraftStorage(
  context: Context,
) : AnnotationDraftStorage {
  private val directory = File(context.filesDir, "audio-annotation-drafts")
  private val resolver = context.contentResolver
  private val json = Json { ignoreUnknownKeys = true }

  override fun copyRecording(
    sourcePath: String,
    displayName: String,
  ): AnnotationDraftSource {
    val id = "draft_${Random.nextLong().toString(16).replace('-', 'n')}"
    val extension = displayName.substringAfterLast('.', "wav").lowercase().takeIf { it in setOf("wav", "wave", "mp3") } ?: "wav"
    if (!directory.exists() && !directory.mkdirs()) throw IOException("Could not create annotation draft storage.")
    val destination = File(directory, "$id.$extension")
    val digest = MessageDigest.getInstance("SHA-256")
    try {
      val input =
        if (sourcePath.startsWith("content://")) {
          resolver.openInputStream(Uri.parse(sourcePath)) ?: throw IOException("Could not open imported audio.")
        } else {
          File(sourcePath.removePrefix("file://")).inputStream()
        }
      input.use { source ->
        destination.outputStream().buffered().use { output ->
          val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
          while (true) {
            val count = source.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
            output.write(buffer, 0, count)
          }
        }
      }
    } catch (exception: Exception) {
      destination.delete()
      throw exception
    }
    return AnnotationDraftSource(id, displayName, destination.absolutePath, digest.digest().toHexString())
  }

  override fun load(id: String): AudioAnnotationDraft? {
    require(id.isSafeDraftId())
    val file = File(directory, "$id.json")
    return if (file.isFile) runCatching { json.decodeFromString<AudioAnnotationDraft>(file.readText()) }.getOrNull() else null
  }

  override fun loadAll(): List<AudioAnnotationDraft> =
    directory
      .listFiles { file -> file.isFile && file.extension == "json" }
      .orEmpty()
      .mapNotNull { file -> runCatching { json.decodeFromString<AudioAnnotationDraft>(file.readText()) }.getOrNull() }
      .sortedByDescending { draft -> draft.updatedAtEpochMs }

  override fun loadLatest(): AudioAnnotationDraft? =
    directory
      .listFiles { file -> file.isFile && file.extension == "json" }
      .orEmpty()
      .mapNotNull { file -> runCatching { json.decodeFromString<AudioAnnotationDraft>(file.readText()) }.getOrNull() }
      .maxByOrNull { draft -> draft.updatedAtEpochMs }

  override fun save(draft: AudioAnnotationDraft) {
    require(draft.id.isSafeDraftId())
    if (!directory.exists() && !directory.mkdirs()) throw IOException("Could not create annotation draft storage.")
    val atomicFile = AtomicFile(File(directory, "${draft.id}.json"))
    val output = atomicFile.startWrite()
    try {
      output.write(json.encodeToString(draft.copy(updatedAtEpochMs = System.currentTimeMillis())).encodeToByteArray())
      atomicFile.finishWrite(output)
    } catch (exception: Exception) {
      atomicFile.failWrite(output)
      throw exception
    }
  }
}

private fun String.isSafeDraftId(): Boolean = isNotBlank() && all { it.isLetterOrDigit() || it == '_' || it == '-' }

private fun ByteArray.toHexString(): String {
  val digits = "0123456789abcdef"
  return buildString(size * 2) {
    for (byte in this@toHexString) {
      val value = byte.toInt() and 0xff
      append(digits[value ushr 4])
      append(digits[value and 0x0f])
    }
  }
}
