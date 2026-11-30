package com.shaku.hero.data

import kotlinx.serialization.Serializable
import kotlin.math.min

internal object AudioResourceLimits {
  const val MAX_DECODED_AUDIO_BUFFER_BYTES = 64L * 1024L * 1024L
  const val MAX_DECODED_AUDIO_SAMPLE_COUNT = 16_777_216
  const val MAX_DECODED_AUDIO_ERROR = "Decoded audio exceeds the 64 MiB analysis-memory limit."
  const val ANALYSIS_SAMPLE_RATE = 48_000
  const val MAX_SOURCE_SAMPLE_RATE = 384_000
}

@Serializable
enum class AudioChannelSelection(
  val cliValue: String,
) {
  MIX("mix"),
  LEFT("left"),
  RIGHT("right"),
  ;

  companion object {
    fun fromCliValue(value: String): AudioChannelSelection? =
      entries.firstOrNull { selection -> selection.cliValue.equals(value, ignoreCase = true) }
  }
}

data class AudioFileData(
  val samples: FloatArray,
  val sampleRate: Int,
  val channels: Int,
)

internal data class AudioSampleBuffer(
  val samples: FloatArray,
  val sampleCount: Int,
) {
  init {
    require(sampleCount in 0..samples.size)
  }
}

data class AudioStreamInfo(
  val sampleRate: Int,
  val channels: Int,
  val durationMs: Long? = null,
  val frameCount: Long? = null,
) {
  fun expectedMonoSampleCount(): Long? =
    frameCount
      ?: durationMs?.let { duration -> (duration.toDouble() * sampleRate / 1_000.0).toLong() }
}

internal class AudioSampleAccumulator(
  expectedSampleCount: Long?,
) {
  private var samples: FloatArray
  var sampleCount = 0
    private set

  init {
    val initialCapacity = expectedSampleCount ?: 0L
    require(initialCapacity in 0L..AudioResourceLimits.MAX_DECODED_AUDIO_SAMPLE_COUNT.toLong()) {
      AudioResourceLimits.MAX_DECODED_AUDIO_ERROR
    }
    samples = FloatArray(initialCapacity.toInt())
  }

  fun append(chunk: FloatArray) {
    val requiredSampleCount = sampleCount.toLong() + chunk.size
    require(requiredSampleCount <= AudioResourceLimits.MAX_DECODED_AUDIO_SAMPLE_COUNT) {
      AudioResourceLimits.MAX_DECODED_AUDIO_ERROR
    }
    if (requiredSampleCount > samples.size) {
      var capacity = samples.size.coerceAtLeast(4_096)
      while (capacity < requiredSampleCount) {
        capacity =
          maxOf(capacity.toLong() * 2L, requiredSampleCount)
            .coerceAtMost(AudioResourceLimits.MAX_DECODED_AUDIO_SAMPLE_COUNT.toLong())
            .toInt()
      }
      samples = samples.copyOf(capacity)
    }
    chunk.copyInto(samples, sampleCount)
    sampleCount = requiredSampleCount.toInt()
  }

  fun finish(): AudioSampleBuffer = AudioSampleBuffer(samples, sampleCount)
}

interface AudioFileReader {
  fun streamAudioFile(
    path: String,
    onInfo: (AudioStreamInfo) -> Unit,
    onSamples: (FloatArray) -> Unit,
    channelSelection: AudioChannelSelection = AudioChannelSelection.MIX,
  )

  fun streamAudioFileCancellable(
    path: String,
    onInfo: (AudioStreamInfo) -> Unit,
    onSamples: (FloatArray) -> Unit,
    ensureActive: () -> Unit,
    channelSelection: AudioChannelSelection = AudioChannelSelection.MIX,
  ) {
    ensureActive()
    streamAudioFile(
      path,
      onInfo = { info ->
        ensureActive()
        onInfo(info)
      },
      onSamples = { samples ->
        ensureActive()
        onSamples(samples)
      },
      channelSelection = channelSelection,
    )
    ensureActive()
  }
}

object WavFileParser {
  fun stream(
    read: (ByteArray, Int, Int) -> Int,
    onInfo: (AudioStreamInfo) -> Unit,
    onSamples: (FloatArray) -> Unit,
    ensureActive: () -> Unit = {},
    channelSelection: AudioChannelSelection = AudioChannelSelection.MIX,
  ) {
    ensureActive()
    val riffHeader = readExactly(read, 12, ensureActive)
    if (readString(riffHeader, 0, 4) != "RIFF" || readString(riffHeader, 8, 4) != "WAVE") {
      throw IllegalArgumentException("Invalid WAV file: missing RIFF/WAVE headers")
    }

    var fmt: FmtChunk? = null
    while (true) {
      ensureActive()
      val chunkHeader = readExactly(read, 8, ensureActive)
      val chunkId = readString(chunkHeader, 0, 4)
      val chunkSize = readIntLE(chunkHeader, 4).toLong() and 0xFFFFFFFFL

      when (chunkId) {
        "fmt " -> {
          if (chunkSize < 16) throw IllegalArgumentException("Invalid WAV file: fmt chunk too short")
          val formatBytes = readExactly(read, minOf(chunkSize, 40L).toInt(), ensureActive)
          fmt = parseFmt(formatBytes, chunkSize.toInt())
          skipExactly(read, chunkSize - formatBytes.size + (chunkSize and 1L), ensureActive)
        }

        "data" -> {
          val format = fmt ?: throw IllegalArgumentException("Invalid WAV file: missing fmt chunk before data")
          validateFormat(format)
          val bytesPerFrame = format.blockAlign
          val bytesPerSample = format.bitsPerSample / 8
          val maxChunkBytes = maxOf(bytesPerFrame, 32_768 / bytesPerFrame * bytesPerFrame)
          val frameCount = chunkSize / bytesPerFrame
          if (chunkSize % bytesPerFrame != 0L) {
            throw IllegalArgumentException("Invalid WAV file: data chunk is not frame-aligned")
          }
          val durationMs = (frameCount * 1000L / format.sampleRate).coerceAtLeast(0L)
          ensureActive()
          onInfo(AudioStreamInfo(format.sampleRate, format.channels, durationMs, frameCount))

          var remaining = chunkSize
          while (remaining > 0) {
            ensureActive()
            val bytesToRead = min(remaining, maxChunkBytes.toLong()).toInt()
            val chunk = readExactly(read, bytesToRead, ensureActive)
            val frames = bytesToRead / bytesPerFrame
            if (frames > 0) {
              val samples = FloatArray(frames)
              var offset = 0
              for (frame in 0 until frames) {
                var sum = 0.0f
                var left = 0.0f
                var right = 0.0f
                for (channel in 0 until format.channels) {
                  val sample = decodeSample(chunk, offset, format)
                  if (channel == 0) left = sample
                  if (channel == 1) right = sample
                  if (channelSelection == AudioChannelSelection.MIX) sum += sample
                  offset += bytesPerSample
                }
                samples[frame] =
                  when (channelSelection) {
                    AudioChannelSelection.MIX -> sum / format.channels.toFloat()
                    AudioChannelSelection.LEFT -> left
                    AudioChannelSelection.RIGHT -> if (format.channels > 1) right else left
                  }
              }
              onSamples(samples)
            }
            remaining -= bytesToRead
          }
          return
        }

        else -> skipExactly(read, chunkSize + (chunkSize and 1L), ensureActive)
      }
    }
  }

  fun parse(
    bytes: ByteArray,
    channelSelection: AudioChannelSelection = AudioChannelSelection.MIX,
  ): AudioFileData {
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
      if (chunkSize < 0 || chunkSize > bytes.size - chunkDataStart) {
        break
      }
      val chunkDataEnd = chunkDataStart + chunkSize

      when (chunkId) {
        "fmt " -> {
          if (chunkSize < 16) {
            throw IllegalArgumentException("Invalid WAV file: fmt chunk too short")
          }
          fmt =
            parseFmt(
              bytes.copyOfRange(chunkDataStart, chunkDataStart + minOf(chunkSize, 40)),
              chunkSize,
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

    return decodeAudio(bytes, dataOffset, dataSize, fmtChunk, channelSelection)
  }

  private fun decodeAudio(
    bytes: ByteArray,
    dataOffset: Int,
    dataSize: Int,
    fmt: FmtChunk,
    channelSelection: AudioChannelSelection,
  ): AudioFileData {
    validateFormat(fmt)
    val frameSize = fmt.blockAlign
    if (dataSize % frameSize != 0) {
      throw IllegalArgumentException("Invalid WAV file: data chunk is not frame-aligned")
    }
    val totalFrames = min(dataSize / frameSize, (bytes.size - dataOffset) / frameSize)
    val samples = FloatArray(totalFrames)
    val bytesPerSample = fmt.bitsPerSample / 8

    var offset = dataOffset
    for (frame in 0 until totalFrames) {
      var sum = 0.0f
      var left = 0.0f
      var right = 0.0f
      for (channel in 0 until fmt.channels) {
        val sample = decodeSample(bytes, offset, fmt)
        if (channel == 0) left = sample
        if (channel == 1) right = sample
        if (channelSelection == AudioChannelSelection.MIX) sum += sample
        offset += bytesPerSample
      }
      samples[frame] =
        when (channelSelection) {
          AudioChannelSelection.MIX -> sum / fmt.channels.toFloat()
          AudioChannelSelection.LEFT -> left
          AudioChannelSelection.RIGHT -> if (fmt.channels > 1) right else left
        }
    }
    return AudioFileData(samples, fmt.sampleRate, fmt.channels)
  }

  private fun validateFormat(fmt: FmtChunk) {
    if (fmt.channels <= 0 || fmt.sampleRate <= 0 || fmt.blockAlign <= 0) {
      throw IllegalArgumentException("Invalid WAV file: bad format values")
    }
    if (fmt.audioFormat != 1 && fmt.audioFormat != 3) {
      throw IllegalArgumentException("Unsupported WAV format: ${fmt.audioFormat}")
    }
    if (fmt.bitsPerSample != 16 && fmt.bitsPerSample != 24 && fmt.bitsPerSample != 32) {
      throw IllegalArgumentException("Unsupported WAV bit depth: ${fmt.bitsPerSample}")
    }
    if (fmt.audioFormat == 3 && (fmt.bitsPerSample != 32 || fmt.validBitsPerSample != 32)) {
      throw IllegalArgumentException("Unsupported WAV float bit depth: ${fmt.validBitsPerSample}")
    }
    if (fmt.validBitsPerSample !in 1..fmt.bitsPerSample) {
      throw IllegalArgumentException("Unsupported WAV valid bit depth: ${fmt.validBitsPerSample}")
    }
    if (fmt.blockAlign != fmt.channels * (fmt.bitsPerSample / 8)) {
      throw IllegalArgumentException("Invalid WAV file: invalid block alignment")
    }
  }

  private fun decodeSample(
    bytes: ByteArray,
    offset: Int,
    fmt: FmtChunk,
  ): Float {
    if (fmt.audioFormat == 3) return Float.fromBits(readIntLE(bytes, offset))
    val raw =
      when (fmt.bitsPerSample) {
        16 -> readShortLE(bytes, offset).toShort().toLong()
        24 -> {
          val sample =
            (bytes[offset].toLong() and 0xFFL) or
              ((bytes[offset + 1].toLong() and 0xFFL) shl 8) or
              ((bytes[offset + 2].toLong() and 0xFFL) shl 16)
          if (sample and 0x800000L != 0L) sample or -0x1000000L else sample
        }
        32 -> readIntLE(bytes, offset).toLong()
        else -> throw IllegalArgumentException("Unsupported WAV bit depth: ${fmt.bitsPerSample}")
      }
    val aligned = raw shr (fmt.bitsPerSample - fmt.validBitsPerSample)
    return (aligned.toDouble() / (1L shl (fmt.validBitsPerSample - 1)).toDouble()).toFloat()
  }

  private fun parseFmt(
    bytes: ByteArray,
    chunkSize: Int,
  ): FmtChunk {
    val format = readShortLE(bytes, 0)
    val bits = readShortLE(bytes, 14)
    var validBits = bits
    var resolvedFormat = format
    if (format == 0xFFFE) {
      if (chunkSize < 40 || bytes.size < 40) {
        throw IllegalArgumentException("Unsupported WAV extensible format")
      }
      val extensionSize = readShortLE(bytes, 16)
      if (extensionSize < 22 || extensionSize > chunkSize - 18) {
        throw IllegalArgumentException("Unsupported WAV extensible format")
      }
      validBits = readShortLE(bytes, 18)
      val guid = bytes.copyOfRange(24, 40)
      val guidTail = byteArrayOf(0, 0, 16, 0, -128, 0, 0, -86, 0, 56, -101, 113)
      resolvedFormat =
        when {
          guid[0].toInt() == 1 &&
            guid[1].toInt() == 0 &&
            guid[2].toInt() == 0 &&
            guid[3].toInt() == 0 &&
            guid.copyOfRange(4, 16).contentEquals(guidTail) -> 1
          guid[0].toInt() == 3 &&
            guid[1].toInt() == 0 &&
            guid[2].toInt() == 0 &&
            guid[3].toInt() == 0 &&
            guid.copyOfRange(4, 16).contentEquals(guidTail) -> 3
          else -> throw IllegalArgumentException("Unsupported WAV extensible subformat")
        }
    }
    return FmtChunk(
      audioFormat = resolvedFormat,
      channels = readShortLE(bytes, 2),
      sampleRate = readIntLE(bytes, 4),
      bitsPerSample = bits,
      blockAlign = readShortLE(bytes, 12),
      validBitsPerSample = validBits,
    )
  }

  private data class FmtChunk(
    val audioFormat: Int,
    val channels: Int,
    val sampleRate: Int,
    val bitsPerSample: Int,
    val blockAlign: Int,
    val validBitsPerSample: Int,
  )

  private fun readExactly(
    read: (ByteArray, Int, Int) -> Int,
    size: Int,
    ensureActive: () -> Unit,
  ): ByteArray {
    val bytes = ByteArray(size)
    var offset = 0
    while (offset < size) {
      ensureActive()
      val count = read(bytes, offset, size - offset)
      if (count <= 0) throw IllegalArgumentException("Invalid WAV file: unexpected end of file")
      offset += count
    }
    return bytes
  }

  private fun skipExactly(
    read: (ByteArray, Int, Int) -> Int,
    size: Long,
    ensureActive: () -> Unit,
  ) {
    val scratch = ByteArray(4096)
    var remaining = size
    while (remaining > 0) {
      ensureActive()
      val count = read(scratch, 0, min(remaining, scratch.size.toLong()).toInt())
      if (count <= 0) throw IllegalArgumentException("Invalid WAV file: unexpected end of file")
      remaining -= count
    }
  }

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
