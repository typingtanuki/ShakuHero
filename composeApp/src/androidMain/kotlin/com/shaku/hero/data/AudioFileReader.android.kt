package com.shaku.hero.data

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.shaku.hero.AndroidContextHolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

actual object AudioFileReader {
  actual fun readAudioFile(path: String): AudioFileData {
    val context = AndroidContextHolder.getContext()
    val uri = if (path.startsWith("content://")) Uri.parse(path) else null
    val lower = path.lowercase()

    if (lower.endsWith(".wav") || lower.endsWith(".wave")) {
      val bytes =
        if (uri != null) {
          context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalArgumentException("Unable to read WAV content from URI.")
        } else {
          File(path).readBytes()
        }
      return WavFileParser.parse(bytes)
    }

    return decodeWithMediaCodec(context, uri, path)
  }

  actual fun streamAudioFile(
    path: String,
    onInfo: (AudioStreamInfo) -> Unit,
    onSamples: (FloatArray) -> Unit,
  ) {
    val context = AndroidContextHolder.getContext()
    val uri = if (path.startsWith("content://")) Uri.parse(path) else null
    val lower = path.lowercase()

    if (lower.endsWith(".wav") || lower.endsWith(".wave")) {
      val bytes =
        if (uri != null) {
          context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalArgumentException("Unable to read WAV content from URI.")
        } else {
          File(path).readBytes()
        }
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
      return
    }

    decodeWithMediaCodecStream(context, uri, path, onInfo, onSamples)
  }
}

private fun decodeWithMediaCodec(
  context: Context,
  uri: Uri?,
  path: String,
): AudioFileData {
  val extractor = MediaExtractor()
  var decoder: MediaCodec? = null

  try {
    if (uri != null) {
      extractor.setDataSource(context, uri, null)
    } else {
      extractor.setDataSource(path)
    }

    var trackIndex = -1
    var inputFormat: MediaFormat? = null

    for (i in 0 until extractor.trackCount) {
      val format = extractor.getTrackFormat(i)
      val mime = format.getString(MediaFormat.KEY_MIME)
      if (mime != null && mime.startsWith("audio/")) {
        trackIndex = i
        inputFormat = format
        break
      }
    }

    if (trackIndex < 0 || inputFormat == null) {
      throw IllegalArgumentException("No audio track found in file.")
    }

    extractor.selectTrack(trackIndex)

    val mime =
      inputFormat.getString(MediaFormat.KEY_MIME)
        ?: throw IllegalArgumentException("Invalid audio mime type.")
    var sampleRate = inputFormat.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44100)
    var channelCount = inputFormat.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 1)
    var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

    decoder = MediaCodec.createDecoderByType(mime)
    decoder.configure(inputFormat, null, null, 0)
    decoder.start()

    val bufferInfo = MediaCodec.BufferInfo()
    val accumulator = FloatAccumulator()
    var inputDone = false
    var outputDone = false

    while (!outputDone) {
      if (!inputDone) {
        val inputIndex = decoder.dequeueInputBuffer(10_000)
        if (inputIndex >= 0) {
          val inputBuffer = decoder.getInputBuffer(inputIndex)
          val sampleSize =
            if (inputBuffer != null) extractor.readSampleData(inputBuffer, 0) else -1

          if (sampleSize < 0) {
            decoder.queueInputBuffer(
              inputIndex,
              0,
              0,
              0L,
              MediaCodec.BUFFER_FLAG_END_OF_STREAM,
            )
            inputDone = true
          } else {
            val presentationTimeUs = extractor.sampleTime
            decoder.queueInputBuffer(inputIndex, 0, sampleSize, presentationTimeUs, 0)
            extractor.advance()
          }
        }
      }

      val outputIndex = decoder.dequeueOutputBuffer(bufferInfo, 10_000)
      when {
        outputIndex >= 0 -> {
          val outputBuffer = decoder.getOutputBuffer(outputIndex)
          if (bufferInfo.size > 0 && outputBuffer != null) {
            outputBuffer.position(bufferInfo.offset)
            outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
            val bytes = ByteArray(bufferInfo.size)
            outputBuffer.get(bytes)
            appendPcmBytes(bytes, pcmEncoding, channelCount, accumulator)
          }
          decoder.releaseOutputBuffer(outputIndex, false)
          if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
            outputDone = true
          }
        }

        outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
          val newFormat = decoder.outputFormat
          sampleRate = newFormat.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
          channelCount = newFormat.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, channelCount)
          pcmEncoding =
            newFormat.getIntegerOrDefault(MediaFormat.KEY_PCM_ENCODING, pcmEncoding)
        }
      }
    }

    return AudioFileData(
      samples = accumulator.toArray(),
      sampleRate = sampleRate,
      channels = channelCount,
    )
  } finally {
    try {
      decoder?.stop()
    } catch (_: Exception) {
    }
    try {
      decoder?.release()
    } catch (_: Exception) {
    }
    try {
      extractor.release()
    } catch (_: Exception) {
    }
  }
}

private fun decodeWithMediaCodecStream(
  context: Context,
  uri: Uri?,
  path: String,
  onInfo: (AudioStreamInfo) -> Unit,
  onSamples: (FloatArray) -> Unit,
) {
  val extractor = MediaExtractor()
  var decoder: MediaCodec? = null

  try {
    if (uri != null) {
      extractor.setDataSource(context, uri, null)
    } else {
      extractor.setDataSource(path)
    }

    var trackIndex = -1
    var inputFormat: MediaFormat? = null

    for (i in 0 until extractor.trackCount) {
      val format = extractor.getTrackFormat(i)
      val mime = format.getString(MediaFormat.KEY_MIME)
      if (mime != null && mime.startsWith("audio/")) {
        trackIndex = i
        inputFormat = format
        break
      }
    }

    if (trackIndex < 0 || inputFormat == null) {
      throw IllegalArgumentException("No audio track found in file.")
    }

    extractor.selectTrack(trackIndex)

    val mime =
      inputFormat.getString(MediaFormat.KEY_MIME)
        ?: throw IllegalArgumentException("Invalid audio mime type.")
    var sampleRate = inputFormat.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, 44100)
    var channelCount = inputFormat.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 1)
    var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
    val durationMs = inputFormat.getLongOrNull(MediaFormat.KEY_DURATION)?.div(1000)

    decoder = MediaCodec.createDecoderByType(mime)
    decoder.configure(inputFormat, null, null, 0)
    decoder.start()

    val bufferInfo = MediaCodec.BufferInfo()
    var inputDone = false
    var outputDone = false
    var infoSent = false

    while (!outputDone) {
      if (!inputDone) {
        val inputIndex = decoder.dequeueInputBuffer(10_000)
        if (inputIndex >= 0) {
          val inputBuffer = decoder.getInputBuffer(inputIndex)
          val sampleSize =
            if (inputBuffer != null) extractor.readSampleData(inputBuffer, 0) else -1

          if (sampleSize < 0) {
            decoder.queueInputBuffer(
              inputIndex,
              0,
              0,
              0L,
              MediaCodec.BUFFER_FLAG_END_OF_STREAM,
            )
            inputDone = true
          } else {
            val presentationTimeUs = extractor.sampleTime
            decoder.queueInputBuffer(inputIndex, 0, sampleSize, presentationTimeUs, 0)
            extractor.advance()
          }
        }
      }

      val outputIndex = decoder.dequeueOutputBuffer(bufferInfo, 10_000)
      when {
        outputIndex >= 0 -> {
          val outputBuffer = decoder.getOutputBuffer(outputIndex)
          if (!infoSent) {
            onInfo(AudioStreamInfo(sampleRate, channelCount, durationMs))
            infoSent = true
          }
          if (bufferInfo.size > 0 && outputBuffer != null) {
            outputBuffer.position(bufferInfo.offset)
            outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
            val bytes = ByteArray(bufferInfo.size)
            outputBuffer.get(bytes)
            val samples = pcmBytesToMonoSamples(bytes, pcmEncoding, channelCount)
            if (samples.isNotEmpty()) {
              onSamples(samples)
            }
          }
          decoder.releaseOutputBuffer(outputIndex, false)
          if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
            outputDone = true
          }
        }

        outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
          val newFormat = decoder.outputFormat
          sampleRate = newFormat.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
          channelCount = newFormat.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, channelCount)
          pcmEncoding =
            newFormat.getIntegerOrDefault(MediaFormat.KEY_PCM_ENCODING, pcmEncoding)
        }
      }
    }

    if (!infoSent) {
      onInfo(AudioStreamInfo(sampleRate, channelCount, durationMs))
    }
  } finally {
    try {
      decoder?.stop()
    } catch (_: Exception) {
    }
    try {
      decoder?.release()
    } catch (_: Exception) {
    }
    try {
      extractor.release()
    } catch (_: Exception) {
    }
  }
}

private fun pcmBytesToMonoSamples(
  bytes: ByteArray,
  encoding: Int,
  channels: Int,
): FloatArray {
  if (channels <= 0) return FloatArray(0)

  return when (encoding) {
    AudioFormat.ENCODING_PCM_16BIT -> {
      val shortBuffer =
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
      val frameCount = shortBuffer.remaining() / channels
      val samples = FloatArray(frameCount)
      for (frame in 0 until frameCount) {
        var sum = 0.0f
        for (ch in 0 until channels) {
          val sample = shortBuffer.get().toInt()
          sum += sample / 32768.0f
        }
        samples[frame] = sum / channels.toFloat()
      }
      samples
    }

    AudioFormat.ENCODING_PCM_FLOAT -> {
      val floatBuffer =
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
      val frameCount = floatBuffer.remaining() / channels
      val samples = FloatArray(frameCount)
      for (frame in 0 until frameCount) {
        var sum = 0.0f
        for (ch in 0 until channels) {
          sum += floatBuffer.get()
        }
        samples[frame] = sum / channels.toFloat()
      }
      samples
    }

    else -> {
      throw IllegalArgumentException("Unsupported PCM encoding: $encoding")
    }
  }
}

private fun MediaFormat.getLongOrNull(key: String): Long? = if (containsKey(key)) getLong(key) else null

private fun appendPcmBytes(
  bytes: ByteArray,
  encoding: Int,
  channels: Int,
  accumulator: FloatAccumulator,
) {
  if (channels <= 0) return

  when (encoding) {
    AudioFormat.ENCODING_PCM_16BIT -> {
      val shortBuffer =
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
      val frameCount = shortBuffer.remaining() / channels
      for (frame in 0 until frameCount) {
        var sum = 0.0f
        for (ch in 0 until channels) {
          val sample = shortBuffer.get().toInt()
          sum += sample / 32768.0f
        }
        accumulator.add(sum / channels.toFloat())
      }
    }

    AudioFormat.ENCODING_PCM_FLOAT -> {
      val floatBuffer =
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
      val frameCount = floatBuffer.remaining() / channels
      for (frame in 0 until frameCount) {
        var sum = 0.0f
        for (ch in 0 until channels) {
          sum += floatBuffer.get()
        }
        accumulator.add(sum / channels.toFloat())
      }
    }

    else -> {
      throw IllegalArgumentException("Unsupported PCM encoding: $encoding")
    }
  }
}

private fun MediaFormat.getIntegerOrDefault(
  key: String,
  fallback: Int,
): Int = if (containsKey(key)) getInteger(key) else fallback

private class FloatAccumulator {
  private var buffer = FloatArray(4096)
  private var size = 0

  fun add(value: Float) {
    if (size == buffer.size) {
      buffer = buffer.copyOf(buffer.size * 2)
    }
    buffer[size++] = value
  }

  fun toArray(): FloatArray = buffer.copyOf(size)
}
