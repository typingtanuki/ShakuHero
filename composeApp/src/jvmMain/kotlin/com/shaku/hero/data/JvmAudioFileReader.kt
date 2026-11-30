package com.shaku.hero.data

import javazoom.jl.decoder.Bitstream
import javazoom.jl.decoder.Decoder
import javazoom.jl.decoder.SampleBuffer
import java.io.BufferedInputStream
import java.io.FileInputStream

class JvmAudioFileReader : AudioFileReader {
  override fun streamAudioFile(
    path: String,
    onInfo: (AudioStreamInfo) -> Unit,
    onSamples: (FloatArray) -> Unit,
    channelSelection: AudioChannelSelection,
  ) {
    streamAudioFileCancellable(path, onInfo, onSamples, {}, channelSelection)
  }

  override fun streamAudioFileCancellable(
    path: String,
    onInfo: (AudioStreamInfo) -> Unit,
    onSamples: (FloatArray) -> Unit,
    ensureActive: () -> Unit,
    channelSelection: AudioChannelSelection,
  ) {
    ensureActive()
    val lower = path.lowercase()
    when {
      lower.endsWith(".wav") || lower.endsWith(".wave") -> {
        if (path.startsWith("annotation-audio://")) {
          val fileName = path.removePrefix("annotation-audio://")
          val resource =
            javaClass.getResourceAsStream("/annotation-audio/$fileName")
              ?: throw IllegalArgumentException("Bundled annotation audio $fileName is not packaged.")
          resource.use { input -> WavFileParser.stream(input::read, onInfo, onSamples, ensureActive, channelSelection) }
        } else {
          FileInputStream(path).use { input -> WavFileParser.stream(input::read, onInfo, onSamples, ensureActive, channelSelection) }
        }
      }
      lower.endsWith(".mp3") -> decodeMp3Stream(path, onInfo, onSamples, ensureActive, channelSelection)
      else -> throw IllegalArgumentException("Unsupported audio format on JVM. Only WAV/MP3 are supported.")
    }
    ensureActive()
  }
}

private fun decodeMp3Stream(
  path: String,
  onInfo: (AudioStreamInfo) -> Unit,
  onSamples: (FloatArray) -> Unit,
  ensureActive: () -> Unit,
  channelSelection: AudioChannelSelection,
) {
  val input = BufferedInputStream(FileInputStream(path))
  val bitstream = Bitstream(input)
  val decoder = Decoder()
  var infoSent = false

  try {
    while (true) {
      ensureActive()
      val header = bitstream.readFrame() ?: break
      ensureActive()
      val output = decoder.decodeFrame(header, bitstream) as SampleBuffer
      val sampleRate = output.sampleFrequency
      val channels = output.channelCount

      if (!infoSent) {
        ensureActive()
        onInfo(AudioStreamInfo(sampleRate, channels, null))
        infoSent = true
      }

      val buffer = output.buffer
      val length = output.bufferLength
      val frameCount = length / channels
      val samples = FloatArray(frameCount)

      var idx = 0
      for (frame in 0 until frameCount) {
        if (frame % 256 == 0) ensureActive()
        var sum = 0.0f
        var first = 0.0f
        var second = 0.0f
        for (channel in 0 until channels) {
          val sample = buffer[idx++].toInt() / 32768.0f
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

      ensureActive()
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
