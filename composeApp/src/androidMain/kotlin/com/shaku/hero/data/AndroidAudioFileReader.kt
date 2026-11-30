package com.shaku.hero.data

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AndroidAudioFileReader(
  private val context: Context,
) : AudioFileReader {
  override fun streamAudioFile(
    path: String,
    onInfo: (AudioStreamInfo) -> Unit,
    onSamples: (FloatArray) -> Unit,
    channelSelection: AudioChannelSelection,
  ) {
    streamAudioFile(path, onInfo, onSamples, {}, channelSelection)
  }

  override fun streamAudioFileCancellable(
    path: String,
    onInfo: (AudioStreamInfo) -> Unit,
    onSamples: (FloatArray) -> Unit,
    ensureActive: () -> Unit,
    channelSelection: AudioChannelSelection,
  ) {
    streamAudioFile(path, onInfo, onSamples, ensureActive, channelSelection)
  }

  private fun streamAudioFile(
    path: String,
    onInfo: (AudioStreamInfo) -> Unit,
    onSamples: (FloatArray) -> Unit,
    ensureActive: () -> Unit,
    channelSelection: AudioChannelSelection,
  ) {
    ensureActive()
    val cancellableOnInfo = { info: AudioStreamInfo ->
      ensureActive()
      onInfo(info)
    }
    val cancellableOnSamples = { samples: FloatArray ->
      ensureActive()
      onSamples(samples)
    }
    val isBundledAnnotationAudio = path.startsWith("annotation-audio://")
    val annotationFileName = path.removePrefix("annotation-audio://")
    val uri = if (path.startsWith("content://")) Uri.parse(path) else null
    val lower = path.lowercase()

    if (lower.endsWith(".wav") || lower.endsWith(".wave")) {
      val input =
        when {
          isBundledAnnotationAudio -> context.assets.open("annotation-audio/$annotationFileName")
          uri != null ->
            context.contentResolver.openInputStream(uri)
              ?: throw IllegalArgumentException("Unable to read WAV content from URI.")
          else -> FileInputStream(File(path))
        }
      input.use {
        WavFileParser.stream(
          read = it::read,
          onInfo = cancellableOnInfo,
          onSamples = cancellableOnSamples,
          ensureActive = ensureActive,
          channelSelection = channelSelection,
        )
      }
      ensureActive()
      return
    }

    decodeWithMediaCodecStream(
      context = context,
      uri = uri,
      path = path,
      onInfo = cancellableOnInfo,
      onSamples = cancellableOnSamples,
      ensureActive = ensureActive,
      channelSelection = channelSelection,
    )
    ensureActive()
  }
}

private fun decodeWithMediaCodecStream(
  context: Context,
  uri: Uri?,
  path: String,
  onInfo: (AudioStreamInfo) -> Unit,
  onSamples: (FloatArray) -> Unit,
  ensureActive: () -> Unit,
  channelSelection: AudioChannelSelection,
) {
  val extractor = MediaExtractor()
  var decoder: MediaCodec? = null

  try {
    ensureActive()
    if (uri != null) {
      extractor.setDataSource(context, uri, null)
    } else {
      extractor.setDataSource(path)
    }

    var trackIndex = -1
    var inputFormat: MediaFormat? = null

    for (i in 0 until extractor.trackCount) {
      ensureActive()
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

    ensureActive()
    decoder = MediaCodec.createDecoderByType(mime)
    decoder.configure(inputFormat, null, null, 0)
    decoder.start()

    val bufferInfo = MediaCodec.BufferInfo()
    var inputDone = false
    var outputDone = false
    var infoSent = false

    while (!outputDone) {
      ensureActive()
      if (!inputDone) {
        val inputIndex = decoder.dequeueInputBuffer(10_000)
        ensureActive()
        if (inputIndex >= 0) {
          val inputBuffer = decoder.getInputBuffer(inputIndex)
          val sampleSize =
            if (inputBuffer != null) extractor.readSampleData(inputBuffer, 0) else -1
          ensureActive()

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
      ensureActive()
      when {
        outputIndex >= 0 -> {
          val outputBuffer = decoder.getOutputBuffer(outputIndex)
          if (!infoSent) {
            onInfo(AudioStreamInfo(sampleRate, channelCount, durationMs))
            infoSent = true
          }
          if (bufferInfo.size > 0 && outputBuffer != null) {
            streamPcmBufferToMonoSamples(
              buffer = outputBuffer,
              offset = bufferInfo.offset,
              size = bufferInfo.size,
              encoding = pcmEncoding,
              channels = channelCount,
              ensureActive = ensureActive,
              onSamples = onSamples,
              channelSelection = channelSelection,
            )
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

private fun streamPcmBufferToMonoSamples(
  buffer: ByteBuffer,
  offset: Int,
  size: Int,
  encoding: Int,
  channels: Int,
  ensureActive: () -> Unit,
  onSamples: (FloatArray) -> Unit,
  channelSelection: AudioChannelSelection,
) {
  if (channels <= 0) return
  val bytesPerSample =
    when (encoding) {
      AudioFormat.ENCODING_PCM_16BIT -> 2
      AudioFormat.ENCODING_PCM_FLOAT -> 4
      else -> throw IllegalArgumentException("Unsupported PCM encoding: $encoding")
    }
  val bytesPerFrame = Math.multiplyExact(bytesPerSample, channels)
  val pcm =
    buffer
      .duplicate()
      .order(ByteOrder.LITTLE_ENDIAN)
      .apply {
        position(offset)
        limit(Math.addExact(offset, size))
      }
  var remainingFrames = pcm.remaining() / bytesPerFrame
  while (remainingFrames > 0) {
    ensureActive()
    val chunkFrames = minOf(4_096, remainingFrames)
    val samples = FloatArray(chunkFrames)
    for (frame in 0 until chunkFrames) {
      var sum = 0.0f
      var first = 0.0f
      var second = 0.0f
      for (channel in 0 until channels) {
        val sample =
          when (encoding) {
            AudioFormat.ENCODING_PCM_16BIT -> pcm.getShort().toFloat() / 32_768.0f
            AudioFormat.ENCODING_PCM_FLOAT -> pcm.getFloat()
            else -> error("Unsupported PCM encoding: $encoding")
          }
        if (channel == 0) first = sample
        if (channel == 1) second = sample
        if (channelSelection == AudioChannelSelection.MIX) sum += sample
      }
      if (channels == 1) second = first
      samples[frame] =
        when (channelSelection) {
          AudioChannelSelection.MIX -> sum / channels.toFloat()
          AudioChannelSelection.LEFT -> first
          AudioChannelSelection.RIGHT -> second
        }
    }
    onSamples(samples)
    remainingFrames -= chunkFrames
  }
}

private fun MediaFormat.getLongOrNull(key: String): Long? = if (containsKey(key)) getLong(key) else null

private fun MediaFormat.getIntegerOrDefault(
  key: String,
  fallback: Int,
): Int = if (containsKey(key)) getInteger(key) else fallback
