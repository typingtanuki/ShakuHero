package com.shaku.hero.data

import kotlin.math.min

data class AudioFileData(
  val samples: FloatArray,
  val sampleRate: Int,
  val channels: Int,
)

data class AudioStreamInfo(
  val sampleRate: Int,
  val channels: Int,
  val durationMs: Long? = null,
)

interface AudioFileReader {
  fun streamAudioFile(
    path: String,
    onInfo: (AudioStreamInfo) -> Unit,
    onSamples: (FloatArray) -> Unit,
  )
}

object WavFileParser {
  fun stream(
    read: (ByteArray, Int, Int) -> Int,
    onInfo: (AudioStreamInfo) -> Unit,
    onSamples: (FloatArray) -> Unit,
  ) {
    val riffHeader = readExactly(read, 12)
    if (readString(riffHeader, 0, 4) != "RIFF" || readString(riffHeader, 8, 4) != "WAVE") {
      throw IllegalArgumentException("Invalid WAV file: missing RIFF/WAVE headers")
    }

    var fmt: FmtChunk? = null
    while (true) {
      val chunkHeader = readExactly(read, 8)
      val chunkId = readString(chunkHeader, 0, 4)
      val chunkSize = readIntLE(chunkHeader, 4).toLong() and 0xFFFFFFFFL

      when (chunkId) {
        "fmt " -> {
          if (chunkSize < 16) throw IllegalArgumentException("Invalid WAV file: fmt chunk too short")
          val format = readExactly(read, 16)
          fmt =
            FmtChunk(
              audioFormat = readShortLE(format, 0),
              channels = readShortLE(format, 2),
              sampleRate = readIntLE(format, 4),
              blockAlign = readShortLE(format, 12),
              bitsPerSample = readShortLE(format, 14),
            )
          skipExactly(read, chunkSize - 16 + (chunkSize and 1L))
        }

        "data" -> {
          val format = fmt ?: throw IllegalArgumentException("Invalid WAV file: missing fmt chunk before data")
          validateFormat(format)
          val bytesPerFrame = format.blockAlign
          val bytesPerSample = format.bitsPerSample / 8
          val maxChunkBytes = maxOf(bytesPerFrame, 32_768 / bytesPerFrame * bytesPerFrame)
          val durationMs = (chunkSize.toDouble() * 1000.0 / (bytesPerFrame * format.sampleRate)).toLong()
          onInfo(AudioStreamInfo(format.sampleRate, format.channels, durationMs))

          var remaining = chunkSize
          while (remaining > 0) {
            val bytesToRead = min(remaining, maxChunkBytes.toLong()).toInt()
            val chunk = readExactly(read, bytesToRead)
            val frames = bytesToRead / bytesPerFrame
            if (frames > 0) {
              val samples = FloatArray(frames)
              var offset = 0
              for (frame in 0 until frames) {
                var sum = 0.0f
                for (channel in 0 until format.channels) {
                  sum += decodeSample(chunk, offset, format.audioFormat)
                  offset += bytesPerSample
                }
                samples[frame] = sum / format.channels.toFloat()
              }
              onSamples(samples)
            }
            remaining -= bytesToRead
          }
          return
        }

        else -> skipExactly(read, chunkSize + (chunkSize and 1L))
      }
    }
  }

  fun parse(bytes: ByteArray): AudioFileData {
    if (bytes.size < 12) {
      throw IllegalArgumentException("Invalid WAV file: too short")
    }

    val riff = readString(bytes, 0, 4)
    val wave = readString(bytes, 8, 4)
    if (riff != "RIFF" || wave != "WAVE") {
      throw IllegalArgumentException("Invalid WAV file: missing RIFF/WAVE headers")
    }

    var fmt: FmtChunk? = null
    var dataOffset = -1
    var dataSize = 0

    var idx = 12
    while (idx + 8 <= bytes.size) {
      val chunkId = readString(bytes, idx, 4)
      val chunkSize = readIntLE(bytes, idx + 4)
      val chunkDataStart = idx + 8
      val chunkDataEnd = chunkDataStart + chunkSize

      if (chunkDataEnd > bytes.size) {
        break
      }

      when (chunkId) {
        "fmt " -> {
          if (chunkSize < 16) {
            throw IllegalArgumentException("Invalid WAV file: fmt chunk too short")
          }
          val audioFormat = readShortLE(bytes, chunkDataStart)
          val channels = readShortLE(bytes, chunkDataStart + 2)
          val sampleRate = readIntLE(bytes, chunkDataStart + 4)
          val blockAlign = readShortLE(bytes, chunkDataStart + 12)
          val bitsPerSample = readShortLE(bytes, chunkDataStart + 14)
          fmt =
            FmtChunk(
              audioFormat = audioFormat,
              channels = channels,
              sampleRate = sampleRate,
              bitsPerSample = bitsPerSample,
              blockAlign = blockAlign,
            )
        }

        "data" -> {
          dataOffset = chunkDataStart
          dataSize = chunkSize
        }
      }

      val padding = chunkSize and 1
      idx = chunkDataEnd + padding
    }

    val fmtChunk = fmt ?: throw IllegalArgumentException("Invalid WAV file: missing fmt chunk")
    if (dataOffset < 0 || dataSize <= 0) {
      throw IllegalArgumentException("Invalid WAV file: missing data chunk")
    }

    return decodeAudio(bytes, dataOffset, dataSize, fmtChunk)
  }

  private fun decodeAudio(
    bytes: ByteArray,
    dataOffset: Int,
    dataSize: Int,
    fmt: FmtChunk,
  ): AudioFileData {
    validateFormat(fmt)
    val frameSize = fmt.blockAlign
    val totalFrames = min(dataSize / frameSize, (bytes.size - dataOffset) / frameSize)
    val samples = FloatArray(totalFrames)
    val bytesPerSample = fmt.bitsPerSample / 8

    var offset = dataOffset
    for (frame in 0 until totalFrames) {
      var sum = 0.0f
      for (channel in 0 until fmt.channels) {
        sum += decodeSample(bytes, offset, fmt.audioFormat)
        offset += bytesPerSample
      }
      samples[frame] = sum / fmt.channels.toFloat()
    }

    return AudioFileData(samples, fmt.sampleRate, fmt.channels)
  }

  private fun validateFormat(fmt: FmtChunk) {
    if (fmt.channels <= 0 || fmt.sampleRate <= 0 || fmt.blockAlign <= 0) {
      throw IllegalArgumentException("Invalid WAV file: bad format values")
    }
    if (fmt.blockAlign != fmt.channels * (fmt.bitsPerSample / 8)) {
      throw IllegalArgumentException("Invalid WAV file: invalid block alignment")
    }
    if (fmt.bitsPerSample !in listOf(16, 32)) {
      throw IllegalArgumentException("Unsupported WAV bit depth: ${fmt.bitsPerSample}")
    }
    if ((fmt.audioFormat == 1 && fmt.bitsPerSample != 16) || (fmt.audioFormat == 3 && fmt.bitsPerSample != 32)) {
      throw IllegalArgumentException("Unsupported WAV format: ${fmt.audioFormat}")
    }
  }

  private fun decodeSample(
    bytes: ByteArray,
    offset: Int,
    format: Int,
  ): Float =
    when (format) {
      1 -> readShortLE(bytes, offset).toShort().toInt() / 32768.0f
      3 -> Float.fromBits(readIntLE(bytes, offset))
      else -> throw IllegalArgumentException("Unsupported WAV format: $format")
    }

  private fun readExactly(
    read: (ByteArray, Int, Int) -> Int,
    size: Int,
  ): ByteArray {
    val bytes = ByteArray(size)
    var offset = 0
    while (offset < size) {
      val count = read(bytes, offset, size - offset)
      if (count <= 0) throw IllegalArgumentException("Invalid WAV file: unexpected end of file")
      offset += count
    }
    return bytes
  }

  private fun skipExactly(
    read: (ByteArray, Int, Int) -> Int,
    size: Long,
  ) {
    val scratch = ByteArray(4096)
    var remaining = size
    while (remaining > 0) {
      val count = read(scratch, 0, min(remaining, scratch.size.toLong()).toInt())
      if (count <= 0) throw IllegalArgumentException("Invalid WAV file: unexpected end of file")
      remaining -= count
    }
  }

  private data class FmtChunk(
    val audioFormat: Int,
    val channels: Int,
    val sampleRate: Int,
    val bitsPerSample: Int,
    val blockAlign: Int,
  )

  private fun readString(
    bytes: ByteArray,
    offset: Int,
    length: Int,
  ): String = bytes.copyOfRange(offset, offset + length).decodeToString()

  private fun readIntLE(
    bytes: ByteArray,
    offset: Int,
  ): Int =
    (bytes[offset].toInt() and 0xFF) or
      ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
      ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
      ((bytes[offset + 3].toInt() and 0xFF) shl 24)

  private fun readShortLE(
    bytes: ByteArray,
    offset: Int,
  ): Int =
    (bytes[offset].toInt() and 0xFF) or
      ((bytes[offset + 1].toInt() and 0xFF) shl 8)
}
