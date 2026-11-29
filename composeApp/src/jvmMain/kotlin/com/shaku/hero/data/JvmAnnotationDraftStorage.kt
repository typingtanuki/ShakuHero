package com.shaku.hero.data

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlin.random.Random

class JvmAnnotationDraftStorage(
  private val directory: File = File(System.getProperty("user.home"), ".shaku-hero/audio-annotation-drafts"),
) : AnnotationDraftStorage {
  private val json = Json { ignoreUnknownKeys = true }

  override fun copyRecording(
    sourcePath: String,
    displayName: String,
  ): AnnotationDraftSource {
    val id = "draft_${Random.nextLong().toString(16).replace('-', 'n')}"
    val extension = displayName.substringAfterLast('.', "wav").lowercase().takeIf { it in setOf("wav", "wave", "mp3") } ?: "wav"
    if (!directory.exists() && !directory.mkdirs()) throw IOException("Could not create annotation draft storage.")
    val sourceAudio = File(directory, "$id.source.$extension")
    val digest = MessageDigest.getInstance("SHA-256")
    try {
      File(sourcePath.removePrefix("file://")).inputStream().use { input ->
        sourceAudio.outputStream().buffered().use { output ->
          val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
          while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
            output.write(buffer, 0, count)
          }
        }
      }
      val playableAudio =
        if (extension == "mp3") {
          File(directory, "$id.wav").also { wav -> transcodeMp3ToWav(sourceAudio, wav) }
        } else {
          sourceAudio
        }
      return AnnotationDraftSource(
        id = id,
        title = displayName,
        audioPath = playableAudio.absolutePath,
        sourceFingerprint = digest.digest().toHexString(),
        sourceAudioPath = sourceAudio.absolutePath,
      )
    } catch (exception: Exception) {
      sourceAudio.delete()
      File(directory, "$id.wav").delete()
      throw exception
    }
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
    val destination = File(directory, "${draft.id}.json")
    val temporary = File(directory, "${draft.id}.json.tmp")
    try {
      temporary.writeText(json.encodeToString(draft.copy(updatedAtEpochMs = System.currentTimeMillis())))
      try {
        Files.move(
          temporary.toPath(),
          destination.toPath(),
          StandardCopyOption.REPLACE_EXISTING,
          StandardCopyOption.ATOMIC_MOVE,
        )
      } catch (exception: AtomicMoveNotSupportedException) {
        Files.move(temporary.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING)
      }
    } catch (exception: Exception) {
      temporary.delete()
      throw exception
    }
  }
}

private fun transcodeMp3ToWav(
  source: File,
  destination: File,
) {
  var sampleRate = 0
  var sampleCount = 0L
  var pcmBuffer = ByteArray(0)
  RandomAccessFile(destination, "rw").use { output ->
    output.setLength(0L)
    output.write(ByteArray(44))
    JvmAudioFileReader().streamAudioFile(
      path = source.absolutePath,
      onInfo = { info -> sampleRate = info.sampleRate },
      onSamples = { samples ->
        val byteCount = samples.size * 2
        if (pcmBuffer.size < byteCount) pcmBuffer = ByteArray(byteCount)
        for (index in samples.indices) {
          val pcm = (samples[index].coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt()
          val offset = index * 2
          pcmBuffer[offset] = pcm.toByte()
          pcmBuffer[offset + 1] = (pcm shr 8).toByte()
        }
        output.write(pcmBuffer, 0, byteCount)
        sampleCount += samples.size
      },
    )
    require(sampleRate > 0 && sampleCount > 0L) { "Could not decode imported MP3 audio." }
    val dataBytes = sampleCount * 2L
    require(dataBytes <= 0xffff_ffffL - 36L) { "Imported MP3 is too large for WAV playback." }
    val header =
      ByteBuffer
        .allocate(44)
        .order(ByteOrder.LITTLE_ENDIAN)
        .put("RIFF".encodeToByteArray())
        .putInt((36L + dataBytes).toInt())
        .put("WAVE".encodeToByteArray())
        .put("fmt ".encodeToByteArray())
        .putInt(16)
        .putShort(1.toShort())
        .putShort(1.toShort())
        .putInt(sampleRate)
        .putInt(sampleRate * 2)
        .putShort(2.toShort())
        .putShort(16.toShort())
        .put("data".encodeToByteArray())
        .putInt(dataBytes.toInt())
        .array()
    output.seek(0L)
    output.write(header)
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
