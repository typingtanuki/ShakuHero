package com.shaku.hero.data

import javazoom.jl.decoder.Bitstream
import javazoom.jl.decoder.Decoder
import javazoom.jl.decoder.SampleBuffer
import java.io.BufferedInputStream
import java.io.FileInputStream
import kotlin.math.min

actual object AudioFileReader {
  actual fun readAudioFile(path: String): AudioFileData {
    var info: AudioStreamInfo? = null
    val accumulator = FloatAccumulator()

    streamAudioFile(
      path = path,
      onInfo = { streamInfo -> info = streamInfo },
      onSamples = { chunk -> accumulator.addAll(chunk) },
    )

    val finalInfo = info ?: throw IllegalArgumentException("Failed to decode audio file.")
    return AudioFileData(
      samples = accumulator.toArray(),
      sampleRate = finalInfo.sampleRate,
      channels = finalInfo.channels,
    )
  }

  actual fun streamAudioFile(
    path: String,
    onInfo: (AudioStreamInfo) -> Unit,
    onSamples: (FloatArray) -> Unit,
  ) {
    val lower = path.lowercase()
    when {
      lower.endsWith(".wav") || lower.endsWith(".wave") -> {
        val bytes = FileBytesReader.readBytes(path)
        val data = WavFileParser.parse(bytes)
        val durationMs = (data.samples.size * 1000L) / data.sampleRate.toLong()
        onInfo(AudioStreamInfo(data.sampleRate, data.channels, durationMs))
        val chunkSize = 8192
        var idx = 0
        while (idx < data.samples.size) {
          val end = min(data.samples.size, idx + chunkSize)
          onSamples(data.samples.copyOfRange(idx, end))
          idx = end
        }
      }

      lower.endsWith(".mp3") -> {
        decodeMp3Stream(path, onInfo, onSamples)
      }

      else -> {
        throw IllegalArgumentException("Unsupported audio format on JVM. Only WAV/MP3 are supported.")
      }
    }
  }
}

private fun decodeMp3Stream(
  path: String,
  onInfo: (AudioStreamInfo) -> Unit,
  onSamples: (FloatArray) -> Unit,
) {
  val input = BufferedInputStream(FileInputStream(path))
  val bitstream = Bitstream(input)
  val decoder = Decoder()
  var infoSent = false

  try {
    while (true) {
      val header = bitstream.readFrame() ?: break
      val output = decoder.decodeFrame(header, bitstream) as SampleBuffer
      val sampleRate = output.sampleFrequency
      val channels = output.channelCount

      if (!infoSent) {
        onInfo(AudioStreamInfo(sampleRate, channels, null))
        infoSent = true
      }

      val buffer = output.buffer
      val length = output.bufferLength
      val frameCount = length / channels
      val samples = FloatArray(frameCount)

      var idx = 0
      for (frame in 0 until frameCount) {
        var sum = 0.0f
        for (ch in 0 until channels) {
          sum += buffer[idx++].toInt() / 32768.0f
        }
        samples[frame] = sum / channels.toFloat()
      }

      onSamples(samples)
      bitstream.closeFrame()
    }

    if (!infoSent) {
      throw IllegalArgumentException("No audio frames decoded from MP3.")
    }
  } finally {
    try {
      bitstream.close()
    } catch (_: Exception) {
    }
    try {
      input.close()
    } catch (_: Exception) {
    }
  }
}

private class FloatAccumulator {
  private var buffer = FloatArray(4096)
  private var size = 0

  fun addAll(values: FloatArray) {
    if (values.isEmpty()) return
    ensureCapacity(size + values.size)
    values.copyInto(buffer, size, 0, values.size)
    size += values.size
  }

  fun toArray(): FloatArray = buffer.copyOf(size)

  private fun ensureCapacity(required: Int) {
    if (required <= buffer.size) return
    var newSize = buffer.size
    while (newSize < required) {
      newSize *= 2
    }
    buffer = buffer.copyOf(newSize)
  }
}
