package com.shaku.hero.cli

import com.shaku.hero.audio.AudioImportPreprocessor
import com.shaku.hero.audio.AudioPreparationProfile
import com.shaku.hero.data.AudioChannelSelection
import com.shaku.hero.data.AudioSampleAccumulator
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
  private const val USAGE =
    "Usage: clean-audio <input.wav|input.wave|input.mp3> <output.wav> [--audio-channel <mix|left|right>]"

  @JvmStatic
  fun main(args: Array<String>) {
    exitProcess(run(args))
  }

  internal fun run(args: Array<String>): Int {
    if (args.any { argument -> argument == "--help" || argument == "-h" }) {
      println(
        "$USAGE\nApplies the annotation audio-conditioning filters and writes mono PCM-16 WAV. " +
          "Use --audio-channel to choose the analysis source for stereo recordings. " +
          "The input recording is never modified.",
      )
      return 0
    }
    val audioChannelSelection =
      when {
        args.size == 2 -> AudioChannelSelection.MIX
        args.size == 4 && args[2] == "--audio-channel" ->
          AudioChannelSelection.fromCliValue(args[3])
            ?: return fail("Invalid audio channel: ${args[3]}. Choose mix, left, or right.")
        else -> return fail("Expected an input audio file, an output WAV path, and optional channel selection.")
      }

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
      val ensureActive = { check(!Thread.currentThread().isInterrupted) { "Audio cleaning was interrupted." } }
      var audioInfo: AudioStreamInfo? = null
      var accumulator: AudioSampleAccumulator? = null
      JvmAudioFileReader().streamAudioFileCancellable(
        path = inputFile.canonicalPath,
        onInfo = { info ->
          audioInfo = info
          accumulator = AudioSampleAccumulator(info.expectedMonoSampleCount())
        },
        onSamples = { chunk ->
          ensureActive()
          checkNotNull(accumulator) { "Audio decoder emitted samples before stream metadata." }.append(chunk)
        },
        ensureActive = ensureActive,
        channelSelection = audioChannelSelection,
      )
      ensureActive()
      val info = checkNotNull(audioInfo) { "No audio metadata was decoded." }
      val decoded = checkNotNull(accumulator).finish()
      require(decoded.sampleCount > 0) { "No audio samples were decoded." }
      val report =
        AudioImportPreprocessor.processInPlace(
          samples = decoded.samples,
          sampleRate = info.sampleRate,
          profile = AudioPreparationProfile.ANNOTATION_V1,
          sourceSampleCount = decoded.sampleCount.toLong(),
          sourceSampleRate = info.sampleRate,
          ensureActive = ensureActive,
          sampleCount = decoded.sampleCount,
        )
      writeWaveAtomically(outputFile.toPath(), decoded.samples, info.sampleRate, decoded.sampleCount)
      println("Wrote cleaned mono WAV: ${outputFile.absolutePath}")
      println(
        "Audio preparation profile: ${report.profile.cliValue}; source ${report.sourceSampleCount} samples at " +
          "${report.sourceSampleRate} Hz; silenced ${report.leadingBlankMs} ms leading and " +
          "${report.trailingBlankMs} ms trailing; normalization gain ${report.normalizationGain}x.",
      )
      println("Analysis channel: ${audioChannelSelection.cliValue}.")
      0
    } catch (exception: Exception) {
      fail("Could not clean audio: ${exception.message ?: exception::class.simpleName}")
    }
  }

  private fun writeWaveAtomically(
    output: Path,
    samples: FloatArray,
    sampleRate: Int,
    sampleCount: Int,
  ) {
    require(sampleCount in 0..samples.size)
    val dataSize = sampleCount.toLong() * Short.SIZE_BYTES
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
        for (index in 0 until sampleCount) {
          val sample = samples[index]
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
}
