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

expect object AudioFileReader {
  fun readAudioFile(path: String): AudioFileData

  fun streamAudioFile(
    path: String,
    onInfo: (AudioStreamInfo) -> Unit,
    onSamples: (FloatArray) -> Unit,
  )
}

object WavFileParser {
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
    val channels = fmt.channels
    val sampleRate = fmt.sampleRate
    val bits = fmt.bitsPerSample
    val format = fmt.audioFormat

    if (channels <= 0 || sampleRate <= 0) {
      throw IllegalArgumentException("Invalid WAV file: bad format values")
    }

    val bytesPerSample = bits / 8
    if (bytesPerSample <= 0) {
      throw IllegalArgumentException("Invalid WAV file: unsupported bit depth $bits")
    }

    val frameSize = bytesPerSample * channels
    if (frameSize <= 0) {
      throw IllegalArgumentException("Invalid WAV file: invalid frame size")
    }

    val totalFrames = min(dataSize / frameSize, (bytes.size - dataOffset) / frameSize)
    val samples = FloatArray(totalFrames)

    var offset = dataOffset
    for (frame in 0 until totalFrames) {
      var sum = 0.0f
      for (ch in 0 until channels) {
        val sample =
          when (format) {
            1 -> { // PCM
              when (bits) {
                16 -> {
                  val s = readShortLE(bytes, offset).toShort().toInt()
                  s / 32768.0f
                }

                else -> throw IllegalArgumentException("Unsupported PCM bit depth: $bits")
              }
            }

            3 -> { // IEEE float
              when (bits) {
                32 -> Float.fromBits(readIntLE(bytes, offset))
                else -> throw IllegalArgumentException("Unsupported float bit depth: $bits")
              }
            }

            else -> throw IllegalArgumentException("Unsupported WAV format: $format")
          }
        sum += sample
        offset += bytesPerSample
      }
      samples[frame] = sum / channels.toFloat()
    }

    return AudioFileData(samples, sampleRate, channels)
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
