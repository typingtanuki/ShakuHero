@file:Suppress("ktlint:standard:filename")

package com.shaku.hero.cli

import com.shaku.hero.audio.AudioFileTranscriber
import com.shaku.hero.audio.AudioPreparationProfile
import com.shaku.hero.audio.AudioTranscription
import com.shaku.hero.audio.FluteTranscriptionEngine
import com.shaku.hero.audio.TranscriptionCleanupMode
import com.shaku.hero.audio.TranscriptionLengthMode
import com.shaku.hero.data.AudioChannelSelection
import com.shaku.hero.data.JvmAudioFileReader
import com.shaku.hero.data.JvmMidiResourceReader
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.MidiShakuConverter
import com.shaku.hero.data.MidiTrackCandidate
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.SongNotationMetadata
import com.shaku.hero.data.SongNotationParser
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister

object TranscribeCli {
  internal val audioCleanupMode = TranscriptionCleanupMode.PRESERVE_EVENTS

  @JvmStatic
  fun main(args: Array<String>) {
    kotlin.system.exitProcess(run(args))
  }

  internal fun run(args: Array<String>): Int {
    if (args.isEmpty()) {
      printUsageAndExit("Missing input file path.")
    }

    val parsed = parseArgs(args)
    val inputPath = parsed.inputPath ?: printUsageAndExit("Missing input file path.")
    val path = inputPath.replaceFirst("~", System.getProperty("user.home"))
    val isMidiInput = path.endsWith(".mid", ignoreCase = true) || path.endsWith(".midi", ignoreCase = true)
    if (isMidiInput) {
      if (parsed.audioPreparationProfile != AudioPreparationProfile.RAW) {
        System.err.println("--audio-preparation is audio-only and cannot be used with MIDI.")
        return 1
      }
      if (parsed.audioChannelSelection != AudioChannelSelection.MIX) {
        System.err.println("--audio-channel is audio-only and cannot be used with MIDI.")
        return 1
      }
      if (parsed.multiPass || parsed.continuousMelody) {
        System.err.println("Audio-only transcription flags cannot be used with MIDI.")
        return 1
      }
      if (parsed.listMidiTracks && parsed.midiTrackIndex != null) {
        System.err.println("--list-tracks and --track cannot be used together.")
        return 1
      }
      val outputPath = parsed.outputPath?.replaceFirst("~", System.getProperty("user.home"))
      if (!parsed.listMidiTracks && outputPath == null) {
        printUsageAndExit("Missing output file path.")
      }
      return transcribeMidi(
        path,
        outputPath,
        parsed.metadata,
        parsed.disableVolume,
        parsed.midiTrackIndex,
        parsed.listMidiTracks,
        parsed.lossless,
      )
    }
    if (parsed.listMidiTracks || parsed.midiTrackIndex != null) {
      System.err.println("--list-tracks and --track require a MIDI input file.")
      return 1
    }
    val outputPath = parsed.outputPath ?: printUsageAndExit("Missing output file path.")
    val target = outputPath.replaceFirst("~", System.getProperty("user.home"))
    val transcriber =
      AudioFileTranscriber(
        JvmAudioFileReader(),
        parsed.audioPreparationProfile,
        parsed.audioChannelSelection,
      )
    val transcription =
      try {
        if (parsed.continuousMelody) {
          transcriber.transcribeContinuousMelody(
            path,
            parsed.length,
            parsed.bpm,
            parsed.multiPass,
            parsed.disableVolume,
            cleanupMode = audioCleanupMode,
            lengthSelectionMode = parsed.lengthSelectionMode,
          )
        } else {
          transcriber.transcribe(
            path,
            parsed.length,
            parsed.bpm,
            parsed.multiPass,
            parsed.disableVolume,
            cleanupMode = audioCleanupMode,
            lengthSelectionMode = parsed.lengthSelectionMode,
          )
        }
      } catch (e: Exception) {
        System.err.println("Failed to decode audio: ${e.message}")
        return 1
      }
    val notes = transcription.notes
    val notation =
      try {
        SongNotationParser.toSongText(AudioTranscriptionExport.song(transcription, parsed, java.io.File(path)))
      } catch (exception: Exception) {
        System.err.println("Failed to export transcription: ${exception.message}")
        return 1
      }
    if (!writeNotation(target, notation)) return 1

    println(formatAudioMetrics(transcription))
    transcription.audioPreparationReport?.let { report ->
      println(
        "Audio preparation profile: ${report.profile.cliValue}; source ${report.sourceSampleCount} samples at " +
          "${report.sourceSampleRate} Hz; silenced ${report.leadingBlankMs} ms leading and " +
          "${report.trailingBlankMs} ms trailing; normalization gain ${report.normalizationGain}x.",
      )
    }
    println("Selected shakuhachi length: ${transcription.length.value}")
    transcription.recordingTuning?.let { estimate ->
      println(
        "Recording tuning estimate: " +
          String.format(
            java.util.Locale.ROOT,
            "%+.1f cents from the pitch table (%d stable non-meri pitches)",
            estimate.offsetCents,
            estimate.stableNonMeriPitchCount,
          ),
      )
    }
    if (notes.isEmpty()) {
      System.err.println("No notes detected in the recording.")
    }
    return audioTranscriptionExitCode(transcription)
  }

  private fun transcribeMidi(
    inputPath: String,
    outputPath: String?,
    metadataOverrides: SongNotationMetadata?,
    disableVolume: Boolean,
    midiTrackIndex: Int?,
    listMidiTracks: Boolean,
    lossless: Boolean,
  ): Int {
    val result = MidiShakuConverter(MidiParser(JvmMidiResourceReader())).processFile(inputPath)
    val failure = result.failure
    if (failure != null) {
      System.err.println(failure.message)
      return 1
    }
    if (listMidiTracks) {
      println(formatMidiTrackList(result.candidates))
      return 0
    }

    val selectedIndex = midiTrackIndex ?: 1
    val candidate =
      result.candidates.getOrNull(selectedIndex - 1) ?: run {
        System.err.println(
          "MIDI track selection $selectedIndex is out of range; ${result.candidates.size} candidates are available. Use --list-tracks.",
        )
        return 1
      }
    val target =
      outputPath ?: run {
        System.err.println("Missing notation output path.")
        return 1
      }

    val song = candidate.song
    val metadata =
      (metadataOverrides ?: SongNotationMetadata()).withFallback(SongNotationMetadata.fromSong(song))

    val outputText =
      if (lossless) {
        val losslessSong =
          song.copy(
            title = metadata.englishTitle?.takeIf { title -> title.isNotBlank() } ?: song.title,
            japaneseTitle = metadata.japaneseTitle,
            school = metadata.school,
            history = metadata.history,
            catalog = metadata.catalog,
            century = metadata.century,
            artist = metadata.artist,
            notes = notesForOutput(song.notes, disableVolume),
          )
        SongNotationParser.toSongText(losslessSong)
      } else {
        notationForOutput(song.notes, song.title, metadata, disableVolume)
      }
    if (!writeNotation(target, outputText)) return 1

    println("Selected MIDI track $selectedIndex: ${song.versionLabel ?: song.title}")
    println("Audio pitch metrics: N/A (MIDI conversion does not use pitch detection).")
    return 0
  }

  internal fun formatMidiTrackList(candidates: List<MidiTrackCandidate>): String =
    candidates
      .mapIndexed { index, candidate ->
        buildString {
          append("${index + 1}. ")
          if (index == 0) append("Recommended — ")
          append(candidate.song.title)
          append(" — ")
          append(candidate.song.versionLabel ?: "Track")
          append(" (pitch-fit score: ${candidate.fitScore}): ")
          append(candidate.recommendationReason)
        }
      }.joinToString("\n")

  internal fun notationForOutput(
    notes: List<ShakuhachiNoteWithRegister>,
    songName: String?,
    metadata: SongNotationMetadata?,
    disableVolume: Boolean,
  ): String = SongNotationParser.toNotationString(notesForOutput(notes, disableVolume), songName, metadata = metadata)

  internal fun notesForOutput(
    notes: List<ShakuhachiNoteWithRegister>,
    disableVolume: Boolean,
  ): List<ShakuhachiNoteWithRegister> =
    if (disableVolume) {
      notes.map { note ->
        note.copy(
          volume = 1f,
          expression = 1f,
          expressionCurve =
            note.expressionCurve.mapNotNull { point ->
              val nonVolumePoint = point.copy(expression = null)
              nonVolumePoint.takeIf {
                it.pitchBend != null ||
                  it.vibrato != null ||
                  it.tremoloAmplitude != null ||
                  it.decay != null ||
                  it.brightness != null ||
                  it.aftertouch != null ||
                  it.portamento != null
              }
            },
          volumeFadeCount = 0,
          volumeCrescendoCount = 0,
          endVolume = null,
        )
      }
    } else {
      notes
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

  internal fun formatAudioMetrics(transcription: AudioTranscription): String =
    buildString {
      append(
        String.format(
          java.util.Locale.ROOT,
          "Mean supported-candidate score per above-threshold frame: %.3f",
          transcription.meanSupportedCandidateScore,
        ),
      )
      append('\n')
      append(
        String.format(
          java.util.Locale.ROOT,
          "Supported-pitch frame coverage: %.2f%% of above-threshold frames",
          transcription.supportedPitchFrameCoverage * 100f,
        ),
      )
      append("\nLength inference ambiguous: ${transcription.lengthIsAmbiguous}")
      if (transcription.lengthIsAmbiguous) {
        val plausibleLengths = transcription.lengthCandidates.joinToString { candidate -> "${candidate.length.value} shaku" }
        append("\nPlausible lengths: $plausibleLengths")
      }
    }

  internal fun audioTranscriptionExitCode(transcription: AudioTranscription): Int = if (transcription.notes.isEmpty()) 1 else 0

  internal fun parseArgs(args: Array<String>): ParsedArgs {
    var bpm: Int? = null
    var length = ShakuhachiLength.L_1_8
    var lengthSelectionMode = TranscriptionLengthMode.AUTOMATIC
    var school: String? = null
    var englishTitle: String? = null
    var japaneseTitle: String? = null
    var history: String? = null
    var catalog: String? = null
    var century: String? = null
    var artist: String? = null
    var disableVolume = false
    var lossless = false
    var multiPass = false
    var continuousMelody = false
    var audioPreparationProfile = AudioPreparationProfile.RAW
    var audioChannelSelection = AudioChannelSelection.MIX
    var listMidiTracks = false
    var midiTrackIndex: Int? = null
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
        "--lossless" -> {
          lossless = true
          i += 1
        }
        "--disable-volume" -> {
          disableVolume = true
          i += 1
        }
        "--multi-pass" -> {
          multiPass = true
          i += 1
        }
        "--continuous-melody" -> {
          continuousMelody = true
          i += 1
        }
        "--audio-preparation" -> {
          val value = args.getOrNull(i + 1) ?: printUsageAndExit("Missing value for --audio-preparation")
          audioPreparationProfile =
            AudioPreparationProfile.fromCliValue(value)
              ?: printUsageAndExit("Invalid audio preparation profile: $value. Choose raw or annotation-v1.")
          i += 2
        }
        "--audio-channel" -> {
          val value = args.getOrNull(i + 1) ?: printUsageAndExit("Missing value for --audio-channel")
          audioChannelSelection =
            AudioChannelSelection.fromCliValue(value)
              ?: printUsageAndExit("Invalid audio channel: $value. Choose mix, left, or right.")
          i += 2
        }
        "--list-tracks" -> {
          listMidiTracks = true
          i += 1
        }
        "--track" -> {
          val value = args.getOrNull(i + 1) ?: printUsageAndExit("Missing value for --track")
          val selectedTrack = value.toIntOrNull() ?: printUsageAndExit("Invalid MIDI track selection: $value")
          if (selectedTrack < 1) printUsageAndExit("MIDI track selection must be at least 1.")
          midiTrackIndex = selectedTrack
          i += 2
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

        "--auto-length" -> {
          lengthSelectionMode = TranscriptionLengthMode.AUTOMATIC
          i += 1
        }
        "--length" -> {
          val value = args.getOrNull(i + 1) ?: printUsageAndExit("Missing value for --length")
          length =
            ShakuhachiLength.entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
              ?: printUsageAndExit("Invalid length: $value")
          lengthSelectionMode = TranscriptionLengthMode.KNOWN_LENGTH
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
      lengthSelectionMode = lengthSelectionMode,
      disableVolume = disableVolume,
      multiPass = multiPass,
      continuousMelody = continuousMelody,
      listMidiTracks = listMidiTracks,
      midiTrackIndex = midiTrackIndex,
      audioPreparationProfile = audioPreparationProfile,
      audioChannelSelection = audioChannelSelection,
      lossless = lossless,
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
        transcribe <input-file> <notation-output-file> [--bpm <int>] [--length <ShakuhachiLength>|--auto-length] [--lossless]
          [--school <value>] [--song <value>] [--song-japanese <value>]
          [--disable-volume] [--multi-pass] [--continuous-melody] [--audio-preparation <raw|annotation-v1>] [--audio-channel <mix|left|right>]
          [--track <number>]
        transcribe <input.mid> --list-tracks

      Examples:
        transcribe some/file.mp3 some/output.txt
        transcribe some/file.wav some/output.txt --bpm 90 --length L_1_8
        transcribe some/file.mid some/output.txt
        transcribe some/file.mid --list-tracks
        transcribe some/file.mid some/output.txt --track 2

      Notes:
        - --disable-volume omits starting volume levels and fade/crescendo markers from notation output
        - --multi-pass runs a finer pitch pass to recover supported short passing notes
        - --continuous-melody collapses interior rests into the preceding pitch; use only for uninterrupted melodies
        - Tempo detection and --bpm apply to WAV/MP3; MIDI uses tempo stored in the file
        - Audio transcription selects flute length automatically unless --length specifies a known length; --auto-length overrides it
        - --length applies to audio transcription; MIDI conversion selects its best-fitting supported length
        - --list-tracks prints ranked convertible MIDI tracks and does not require a notation output path
        - --track selects a 1-based candidate from --list-tracks; the recommended first candidate is the default
        - WAV/MP3 use pYIN audio analysis; MIDI pitch metrics are not applicable.
        - --audio-preparation selects raw input (default) or the shared annotation-v1 conditioning profile for WAV/MP3; the selected profile and report are recorded in the export.
        - --audio-channel selects mono mix, stereo left, or stereo right for WAV/MP3; original playback/source file is unchanged.
        - Audio candidate score and coverage describe detector support, not calibrated accuracy; length ambiguity is reported separately, and the metrics do not gate exit status.
        - Audio output uses @ShakuHeroSong/1 lossless format by default: JSON is authoritative; the following notation is a readable preview.
        - MIDI output is readable notation by default; --lossless writes @ShakuHeroSong/1 with authoritative song JSON and a readable notation preview; the Gradle task accepts -Plossless=true.
        - Audio exports retain source/generator SHA-256, options, timing, selected length, BPM, detector support and structural review flags. Generator hash is null when running unpackaged classes.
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
    val lengthSelectionMode: TranscriptionLengthMode,
    val disableVolume: Boolean,
    val multiPass: Boolean,
    val continuousMelody: Boolean,
    val listMidiTracks: Boolean,
    val midiTrackIndex: Int?,
    val metadata: SongNotationMetadata?,
    val lossless: Boolean,
    val audioPreparationProfile: AudioPreparationProfile = AudioPreparationProfile.RAW,
    val audioChannelSelection: AudioChannelSelection = AudioChannelSelection.MIX,
  )
}
