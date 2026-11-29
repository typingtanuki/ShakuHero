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
  ) {
    streamAudioFileCancellable(path, onInfo, onSamples, {})
  }

  override fun streamAudioFileCancellable(
    path: String,
    onInfo: (AudioStreamInfo) -> Unit,
    onSamples: (FloatArray) -> Unit,
    ensureActive: () -> Unit,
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
          resource.use { input -> WavFileParser.stream(input::read, onInfo, onSamples, ensureActive) }
        } else {
          FileInputStream(path).use { input -> WavFileParser.stream(input::read, onInfo, onSamples, ensureActive) }
        }
      }

      lower.endsWith(".mp3") -> {
        decodeMp3Stream(path, onInfo, onSamples, ensureActive)
      }

      else -> {
        throw IllegalArgumentException("Unsupported audio format on JVM. Only WAV/MP3 are supported.")
      }
    }
    ensureActive()
  }
}

private fun decodeMp3Stream(
  path: String,
  onInfo: (AudioStreamInfo) -> Unit,
  onSamples: (FloatArray) -> Unit,
  ensureActive: () -> Unit,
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
        for (ch in 0 until channels) {
          sum += buffer[idx++].toInt() / 32768.0f
        }
        samples[frame] = sum / channels.toFloat()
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
