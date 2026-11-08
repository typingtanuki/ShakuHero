@file:Suppress("ktlint:standard:filename")

package com.shaku.hero.cli

import com.shaku.hero.audio.FluteTranscriptionEngine
import com.shaku.hero.audio.TempoDetector
import com.shaku.hero.data.AudioStreamInfo
import com.shaku.hero.data.JvmAudioFileReader
import com.shaku.hero.data.JvmMidiResourceReader
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.SongNotationMetadata
import com.shaku.hero.data.SongNotationParser
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

object TranscribeCli {
  @JvmStatic
  fun main(args: Array<String>) {
    kotlin.system.exitProcess(run(args))
  }

  private fun run(args: Array<String>): Int {
    if (args.isEmpty()) {
      printUsageAndExit("Missing input file path.")
    }

    val parsed = parseArgs(args)
    val inputPath = parsed.inputPath ?: printUsageAndExit("Missing input file path.")
    val outputPath = parsed.outputPath ?: printUsageAndExit("Missing output file path.")
    val path = inputPath.replaceFirst("~", System.getProperty("user.home"))
    val target = outputPath.replaceFirst("~", System.getProperty("user.home"))
    if (path.endsWith(".mid", ignoreCase = true) || path.endsWith(".midi", ignoreCase = true)) {
      if (parsed.multiPass) {
        System.err.println("--multi-pass applies only to audio transcription.")
        return 1
      }
      return transcribeMidi(path, target, parsed.metadata, parsed.disableVolume)
    }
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
                  multiPass = parsed.multiPass,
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
    val confidence = finalSession.meanDetectedPitchConfidence
    val notation =
      notationForOutput(
        notes,
        parsed.metadata?.englishTitle,
        parsed.metadata,
        parsed.disableVolume,
      )
    if (!writeNotation(target, notation)) return 1

    println(String.format(java.util.Locale.ROOT, "Transcription confidence: %.2f%%", confidence * 100f))
    if (notes.isEmpty()) {
      System.err.println("No notes detected in the recording.")
    }
    return if (confidence < MINIMUM_TRANSCRIPTION_CONFIDENCE) 1 else 0
  }

  private fun transcribeMidi(
    inputPath: String,
    outputPath: String,
    metadataOverrides: SongNotationMetadata?,
    disableVolume: Boolean,
  ): Int {
    val songs = MidiShakuConverter(MidiParser(JvmMidiResourceReader())).processFile(inputPath)
    val song =
      songs.firstOrNull() ?: run {
        System.err.println("No shakuhachi-compatible tracks could be converted from the MIDI file.")
        return 1
      }
    val metadata =
      (metadataOverrides ?: SongNotationMetadata()).withFallback(SongNotationMetadata.fromSong(song))
    val notation = notationForOutput(song.notes, song.title, metadata, disableVolume)
    if (!writeNotation(outputPath, notation)) return 1

    println("Transcription confidence: N/A (MIDI conversion does not use pitch detection).")
    return 0
  }

  internal fun notationForOutput(
    notes: List<ShakuhachiNoteWithRegister>,
    songName: String?,
    metadata: SongNotationMetadata?,
    disableVolume: Boolean,
  ): String {
    val exportNotes =
      if (disableVolume) {
        notes.map { note ->
          note.copy(
            volume = 1f,
            expression = 1f,
            expressionCurve = emptyList(),
            volumeFadeCount = 0,
            volumeCrescendoCount = 0,
          )
        }
      } else {
        notes
      }
    return SongNotationParser.toNotationString(exportNotes, songName, metadata = metadata)
  }

  private fun writeNotation(
    outputPath: String,
    notation: String,
  ): Boolean =
    try {
      java.io.File(outputPath).writeText(notation)
      true
    } catch (e: Exception) {
      System.err.println("Failed to write notation: ${e.message}")
      false
    }

  private const val MINIMUM_TRANSCRIPTION_CONFIDENCE = 0.8f

  internal fun parseArgs(args: Array<String>): ParsedArgs {
    var bpm: Int? = null
    var length = ShakuhachiLength.L_1_8
    var school: String? = null
    var englishTitle: String? = null
    var japaneseTitle: String? = null
    var history: String? = null
    var catalog: String? = null
    var century: String? = null
    var artist: String? = null
    var disableVolume = false
    var multiPass = false
    var inputPath: String? = null
    var outputPath: String? = null

    var i = 0
    while (i < args.size) {
      when (val arg = args[i]) {
        "--school" -> {
          school = args.getOrNull(i + 1) ?: printUsageAndExit("Missing value for --school")
          i += 2
        }
        "--song" -> {
          englishTitle = args.getOrNull(i + 1) ?: printUsageAndExit("Missing value for --song")
          i += 2
        }

        "--song-japanese" -> {
          japaneseTitle = args.getOrNull(i + 1) ?: printUsageAndExit("Missing value for --song-japanese")
          i += 2
        }

        "--history" -> {
          history = args.getOrNull(i + 1) ?: printUsageAndExit("Missing value for --history")
          i += 2
        }

        "--catalog" -> {
          catalog = args.getOrNull(i + 1) ?: printUsageAndExit("Missing value for --catalog")
          i += 2
        }

        "--century" -> {
          century = args.getOrNull(i + 1) ?: printUsageAndExit("Missing value for --century")
          i += 2
        }

        "--artist" -> {
          artist = args.getOrNull(i + 1) ?: printUsageAndExit("Missing value for --artist")
          i += 2
        }
        "--disable-volume" -> {
          disableVolume = true
          i += 1
        }
        "--multi-pass" -> {
          multiPass = true
          i += 1
        }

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
          if (inputPath == null) {
            inputPath = arg
          } else if (outputPath == null) {
            outputPath = arg
          } else {
            printUsageAndExit("Unexpected argument: $arg")
          }
          i += 1
        }
      }
    }

    return ParsedArgs(
      inputPath = inputPath,
      outputPath = outputPath,
      bpm = bpm,
      length = length,
      disableVolume = disableVolume,
      multiPass = multiPass,
      metadata =
        if (
          school != null ||
          englishTitle != null ||
          japaneseTitle != null ||
          history != null ||
          catalog != null ||
          century != null ||
          artist != null
        ) {
          SongNotationMetadata(
            school = school,
            englishTitle = englishTitle,
            japaneseTitle = japaneseTitle,
            history = history,
            catalog = catalog,
            century = century,
            artist = artist,
          )
        } else {
          null
        },
    )
  }

  private fun printUsageAndExit(error: String?): Nothing {
    if (error != null) {
      System.err.println(error)
      System.err.println()
    }
    System.err.println(
      """
      Usage:
        transcribe <input-file> <notation-output-file> [--bpm <int>] [--length <ShakuhachiLength>]
          [--school <value>] [--song <value>] [--song-japanese <value>]
          [--disable-volume] [--multi-pass]

      Examples:
        transcribe some/file.mp3 some/output.txt
        transcribe some/file.wav some/output.txt --bpm 90 --length L_1_8
        transcribe some/file.mid some/output.txt

      Notes:
        - --disable-volume omits starting volume levels and fade/crescendo markers from notation output
        - --multi-pass runs a finer pitch pass to recover supported short passing notes
        - Tempo detection and --bpm apply to WAV/MP3; MIDI uses tempo stored in the file
        - --length applies to audio transcription; MIDI conversion selects its best-fitting supported length
        - WAV/MP3 use audio pitch detection. MIDI uses MIDI note conversion and reports detector confidence as not applicable.
        - The 80% confidence gate applies only to audio.
        - Metadata flags populate the notation header; explicit values override MIDI metadata
        - Multiline metadata values are JSON-quoted in the notation header
        - Supported formats on JVM: WAV, MP3, MIDI
        - ShakuhachiLength values: ${ShakuhachiLength.entries.joinToString(", ") { it.name }}
      """.trimIndent(),
    )
    kotlin.system.exitProcess(1)
  }

  internal data class ParsedArgs(
    val inputPath: String?,
    val outputPath: String?,
    val bpm: Int?,
    val length: ShakuhachiLength,
    val disableVolume: Boolean,
    val multiPass: Boolean,
    val metadata: SongNotationMetadata?,
  )
}
