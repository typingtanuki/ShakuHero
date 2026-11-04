@file:Suppress("ktlint:standard:filename")

package com.shaku.hero.cli

import com.shaku.hero.audio.FluteTranscriptionEngine
import com.shaku.hero.audio.TempoDetector
import com.shaku.hero.data.AudioStreamInfo
import com.shaku.hero.data.JvmAudioFileReader
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.SongNotationParser

object TranscribeCli {
  @JvmStatic
  fun main(args: Array<String>) {
    kotlin.system.exitProcess(run(args))
  }

  private fun run(args: Array<String>): Int {
    if (args.isEmpty()) {
      printUsageAndExit("Missing audio file path.")
    }

    val parsed = parseArgs(args)
    val inputPath = parsed.audioPath ?: printUsageAndExit("Missing audio file path.")
    val outputPath = parsed.outputPath ?: printUsageAndExit("Missing output file path.")
    val path = inputPath.replaceFirst("~", System.getProperty("user.home"))
    val target = outputPath.replaceFirst("~", System.getProperty("user.home"))
    val engine = FluteTranscriptionEngine()
    val audioFileReader = JvmAudioFileReader()
    var streamInfo: AudioStreamInfo? = null
    var session: FluteTranscriptionEngine.TranscriptionSession? = null

    try {
      val bpm =
        parsed.bpm ?: run {
          var tempoSession: TempoDetector.Session? = null
          audioFileReader.streamAudioFile(
            path = path,
            onInfo = { info -> tempoSession = TempoDetector.newSession(info.sampleRate) },
            onSamples = { chunk -> tempoSession?.addSamples(chunk) },
          )
          TempoDetector.bpmOrDefault(tempoSession?.finish()).coerceIn(
            FluteTranscriptionEngine.TranscriptionConfig.MIN_BPM,
            FluteTranscriptionEngine.TranscriptionConfig.MAX_BPM,
          )
        }
      audioFileReader.streamAudioFile(
        path = path,
        onInfo = { info: AudioStreamInfo ->
          streamInfo = info
          session =
            engine.createSession(
              config =
                FluteTranscriptionEngine.TranscriptionConfig(
                  length = parsed.length,
                  bpm = bpm,
                ),
              sampleRate = info.sampleRate,
              totalDurationMs = info.durationMs,
            )
        },
        onSamples = { chunk: FloatArray -> session?.addSamples(chunk) },
      )
    } catch (e: Exception) {
      System.err.println("Failed to decode audio: ${e.message}")
      return 1
    }

    val finalSession = session
    if (finalSession == null || streamInfo == null) {
      System.err.println("Failed to initialize audio decoder.")
      return 1
    }

    val notes = finalSession.finish()
    val notation = SongNotationParser.toNotationString(notes, null)
    try {
      java.io.File(target).writeText(notation)
    } catch (e: Exception) {
      System.err.println("Failed to write notation: ${e.message}")
      return 1
    }

    val confidence = finalSession.meanDetectedPitchConfidence
    println(String.format(java.util.Locale.ROOT, "Transcription confidence: %.2f%%", confidence * 100f))
    if (notes.isEmpty()) {
      System.err.println("No notes detected in the recording.")
    }
    return if (confidence < MINIMUM_TRANSCRIPTION_CONFIDENCE) 1 else 0
  }

  private const val MINIMUM_TRANSCRIPTION_CONFIDENCE = 0.8f

  private fun parseArgs(args: Array<String>): ParsedArgs {
    var bpm: Int? = null
    var length = ShakuhachiLength.L_1_8
    var audioPath: String? = null
    var outputPath: String? = null

    var i = 0
    while (i < args.size) {
      when (val arg = args[i]) {
        "--bpm" -> {
          val value = args.getOrNull(i + 1) ?: printUsageAndExit("Missing value for --bpm")
          val parsedBpm = value.toIntOrNull() ?: printUsageAndExit("Invalid bpm: $value")
          val supportedBpm =
            FluteTranscriptionEngine.TranscriptionConfig.MIN_BPM..FluteTranscriptionEngine.TranscriptionConfig.MAX_BPM
          if (parsedBpm !in supportedBpm) {
            printUsageAndExit(
              "BPM must be between ${FluteTranscriptionEngine.TranscriptionConfig.MIN_BPM} and ${FluteTranscriptionEngine.TranscriptionConfig.MAX_BPM}",
            )
          }
          bpm = parsedBpm
          i += 2
        }

        "--length" -> {
          val value = args.getOrNull(i + 1) ?: printUsageAndExit("Missing value for --length")
          length =
            ShakuhachiLength.entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
              ?: printUsageAndExit("Invalid length: $value")
          i += 2
        }

        "--help", "-h" -> {
          printUsageAndExit(null)
        }

        else -> {
          if (audioPath == null) {
            audioPath = arg
          } else if (outputPath == null) {
            outputPath = arg
          } else {
            printUsageAndExit("Unexpected argument: $arg")
          }
          i += 1
        }
      }
    }

    return ParsedArgs(audioPath = audioPath, outputPath = outputPath, bpm = bpm, length = length)
  }

  private fun printUsageAndExit(error: String?): Nothing {
    if (error != null) {
      System.err.println(error)
      System.err.println()
    }
    System.err.println(
      """
      Usage:
        transcribe <audio-file> <notation-output-file> [--bpm <int>] [--length <ShakuhachiLength>]

      Examples:
        transcribe some/file.mp3 some/output.txt
        transcribe some/file.wav some/output.txt --bpm 90 --length L_1_8

      Notes:
        - BPM is detected automatically unless --bpm is supplied; values are limited to 40..120 BPM and low-confidence detection falls back to 80 BPM
        - Supported formats on JVM: WAV, MP3
        - ShakuhachiLength values: ${ShakuhachiLength.entries.joinToString(", ") { it.name }}
      """.trimIndent(),
    )
    kotlin.system.exitProcess(1)
  }

  private data class ParsedArgs(
    val audioPath: String?,
    val outputPath: String?,
    val bpm: Int?,
    val length: ShakuhachiLength,
  )
}
