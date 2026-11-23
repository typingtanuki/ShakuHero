package com.shaku.hero.cli

import com.shaku.hero.audio.AudioImportPreprocessor
import com.shaku.hero.data.AudioStreamInfo
import com.shaku.hero.data.JvmAudioFileReader
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import kotlin.math.roundToInt
import kotlin.system.exitProcess

object AudioCleaningCli {
  private const val USAGE = "Usage: clean-audio <input.wav|input.wave|input.mp3> <output.wav>"

  @JvmStatic
  fun main(args: Array<String>) {
    exitProcess(run(args))
  }

  internal fun run(args: Array<String>): Int {
    if (args.any { argument -> argument == "--help" || argument == "-h" }) {
      println(
        "$USAGE\nApplies the annotation audio-conditioning filters and writes mono PCM-16 WAV. " +
          "The input recording is never modified.",
      )
      return 0
    }
    if (args.size != 2) return fail("Expected an input audio file and an output WAV path.")

    val inputFile = File(expandHome(args[0]))
    val outputFile = File(expandHome(args[1]))
    if (!inputFile.isFile) return fail("Input file does not exist: ${inputFile.path}")
    if (inputFile.extension.lowercase() !in setOf("wav", "wave", "mp3")) {
      return fail("Unsupported input type. Use WAV, WAVE, or MP3.")
    }
    if (outputFile.extension.lowercase() !in setOf("wav", "wave")) {
      return fail("Output must use a .wav or .wave extension.")
    }
    if (inputFile.canonicalFile == outputFile.canonicalFile) {
      return fail("Input and output paths must be different; the source recording is never overwritten.")
    }

    return try {
      var audioInfo: AudioStreamInfo? = null
      val sampleBuffer = FloatArrayBuffer()
      JvmAudioFileReader().streamAudioFile(
        inputFile.canonicalPath,
        onInfo = { info -> audioInfo = info },
        onSamples = sampleBuffer::append,
      )
      val info = audioInfo ?: error("No audio metadata was decoded.")
      val samples = sampleBuffer.toFloatArray()
      require(samples.isNotEmpty()) { "No audio samples were decoded." }
      val report = AudioImportPreprocessor.processInPlace(samples, info.sampleRate)
      writeWaveAtomically(outputFile.toPath(), samples, info.sampleRate)
      println("Wrote cleaned mono WAV: ${outputFile.absolutePath}")
      println(
        "Silenced edge blanks: ${report.leadingBlankMs} ms before, ${report.trailingBlankMs} ms after; " +
          "normalization gain ${report.normalizationGain}x.",
      )
      0
    } catch (exception: Exception) {
      fail("Could not clean audio: ${exception.message ?: exception::class.simpleName}")
    }
  }

  private fun writeWaveAtomically(
    output: Path,
    samples: FloatArray,
    sampleRate: Int,
  ) {
    val dataSize = samples.size.toLong() * Short.SIZE_BYTES
    require(dataSize <= Int.MAX_VALUE - 36L) { "Audio is too large for a standard WAV file." }
    val absoluteOutput = output.toAbsolutePath()
    val parent = absoluteOutput.parent ?: error("Output path has no parent directory.")
    Files.createDirectories(parent)
    val temporary = Files.createTempFile(parent, ".shaku-clean-", ".tmp")
    try {
      Files.newOutputStream(temporary).use { stream ->
        val buffer = ByteBuffer.allocate(8192).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray(Charsets.US_ASCII))
        buffer.putInt(36 + dataSize.toInt())
        buffer.put("WAVEfmt ".toByteArray(Charsets.US_ASCII))
        buffer.putInt(16)
        buffer.putShort(1.toShort())
        buffer.putShort(1.toShort())
        buffer.putInt(sampleRate)
        buffer.putInt(sampleRate * Short.SIZE_BYTES)
        buffer.putShort(Short.SIZE_BYTES.toShort())
        buffer.putShort(16.toShort())
        buffer.put("data".toByteArray(Charsets.US_ASCII))
        buffer.putInt(dataSize.toInt())
        for (sample in samples) {
          if (buffer.remaining() < Short.SIZE_BYTES) {
            stream.write(buffer.array(), 0, buffer.position())
            buffer.clear()
          }
          buffer.putShort((sample.coerceIn(-1f, 1f) * Short.MAX_VALUE).roundToInt().toShort())
        }
        stream.write(buffer.array(), 0, buffer.position())
      }
      try {
        Files.move(temporary, absoluteOutput, ATOMIC_MOVE, REPLACE_EXISTING)
      } catch (_: AtomicMoveNotSupportedException) {
        Files.move(temporary, absoluteOutput, REPLACE_EXISTING)
      }
    } finally {
      Files.deleteIfExists(temporary)
    }
  }

  private fun expandHome(path: String): String =
    if (path == "~" || path.startsWith("~/") || path.startsWith("~\\")) {
      System.getProperty("user.home") + path.drop(1)
    } else {
      path
    }

  private fun fail(message: String): Int {
    System.err.println(message)
    System.err.println(USAGE)
    return 1
  }

  private class FloatArrayBuffer {
    private var values = FloatArray(32_768)
    private var size = 0

    fun append(chunk: FloatArray) {
      val requiredSize = size.toLong() + chunk.size
      require(requiredSize <= Int.MAX_VALUE) { "Decoded audio is too large to process in memory." }
      if (requiredSize > values.size) {
        var newCapacity = values.size
        while (newCapacity < requiredSize) {
          newCapacity = (newCapacity.toLong() * 2L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }
        values = values.copyOf(newCapacity)
      }
      chunk.copyInto(values, destinationOffset = size)
      size = requiredSize.toInt()
    }

    fun toFloatArray(): FloatArray = values.copyOf(size)
  }
}
