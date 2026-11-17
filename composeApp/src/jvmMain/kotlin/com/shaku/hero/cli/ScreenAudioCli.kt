package com.shaku.hero.cli

import com.shaku.hero.audio.AudioScreeningAnalyzer
import com.shaku.hero.audio.AudioScreeningReport
import com.shaku.hero.audio.ScreeningOutcome
import com.shaku.hero.audio.YamnetAudioEventClassifier
import com.shaku.hero.data.AudioStreamInfo
import com.shaku.hero.data.JvmAudioFileReader
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.DigestInputStream
import java.security.MessageDigest

object ScreenAudioCli {
  private const val USAGE =
    "Usage: screen-audio [--output <report.jsonl>] [--model <yamnet.onnx>] " +
      "[--candidate-threshold <0..1>] [--filter <outcome>] " +
      "<audio-file-or-directory>..."
  private val json = Json { explicitNulls = false }

  @JvmStatic
  fun main(args: Array<String>) {
    kotlin.system.exitProcess(run(args))
  }

  internal fun run(args: Array<String>): Int {
    val parsed = parseArgs(args) ?: return if (args.any { it == "--help" || it == "-h" }) 0 else 2
    val inputFiles =
      try {
        collectInputFiles(parsed.inputPaths)
      } catch (exception: Exception) {
        System.err.println("Input error: ${exception.message}")
        return 2
      }
    if (inputFiles.isEmpty()) {
      System.err.println("No WAV, WAVE, or MP3 files found.")
      return 2
    }

    val classifier =
      try {
        YamnetAudioEventClassifier.load(parsed.modelPath)
      } catch (exception: Exception) {
        System.err.println("Unable to load YAMNet: ${exception.message}")
        return 2
      }

    var candidateCount = 0
    var mixedCount = 0
    var uncertainCount = 0
    var failedCount = 0
    val reportFile = File(parsed.outputPath).absoluteFile
    val reportParent = reportFile.parentFile ?: File(".").absoluteFile
    if (!reportParent.isDirectory && !reportParent.mkdirs()) {
      classifier.close()
      System.err.println("Unable to create report directory: ${reportParent.path}")
      return 2
    }
    val temporaryFile =
      try {
        Files.createTempFile(reportParent.toPath(), "screen-audio-", ".tmp").toFile()
      } catch (exception: Exception) {
        classifier.close()
        System.err.println("Unable to create temporary report: ${exception.message}")
        return 2
      }

    return try {
      classifier.use { model ->
        temporaryFile.bufferedWriter(Charsets.UTF_8).use { writer ->
          for (inputFile in inputFiles) {
            val report = screenFile(inputFile, model, parsed.candidateThreshold)
            writer.appendLine(json.encodeToString(report))
            when (report.outcome) {
              ScreeningOutcome.SOLO_LIKELY -> candidateCount++
              ScreeningOutcome.MIXED -> mixedCount++
              ScreeningOutcome.UNCERTAIN -> uncertainCount++
            }
            if (report.error != null) failedCount++
            if (parsed.filter == null || parsed.filter == report.outcome) {
              val windScore = report.aggregateScores["wind"] ?: 0f
              val fluteScore = report.aggregateScores["flute"] ?: 0f
              println("${report.path}\t${report.outcome.serializedName()}\twind=${maxOf(windScore, fluteScore)}")
            }
          }
        }
      }
      try {
        Files.move(temporaryFile.toPath(), reportFile.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
      } catch (_: Exception) {
        Files.move(temporaryFile.toPath(), reportFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
      }
      System.err.println(
        "Screened ${inputFiles.size} files: $candidateCount solo-likely candidates, $mixedCount mixed, $uncertainCount uncertain, $failedCount failed; report: ${reportFile.path}",
      )
      0
    } catch (exception: Exception) {
      temporaryFile.delete()
      System.err.println("Screening failed: ${exception.message}")
      1
    }
  }

  private fun screenFile(
    file: File,
    classifier: YamnetAudioEventClassifier,
    candidateThreshold: Float,
  ): AudioScreeningReport {
    val normalizedPath = file.canonicalPath
    var contentSha256 = ""
    return try {
      contentSha256 = sha256(file)
      val decodedAudio = decode(file.path)
      AudioScreeningAnalyzer.analyze(
        path = normalizedPath,
        samples = decodedAudio.samples,
        sampleRate = decodedAudio.info.sampleRate,
        contentSha256 = contentSha256,
        classifier = classifier,
        candidateThreshold = candidateThreshold,
      )
    } catch (exception: Exception) {
      AudioScreeningReport(
        path = normalizedPath,
        durationMs = 0,
        contentSha256 = contentSha256,
        modelVersion = classifier.modelVersion,
        policyVersion = "yamnet-solo-candidate-prototype-1",
        outcome = ScreeningOutcome.UNCERTAIN,
        reasonCodes = listOf("audio_read_failed"),
        aggregateScores = emptyMap(),
        activeWindowCount = 0,
        windows = emptyList(),
        error = exception.message ?: exception::class.simpleName,
      )
    }
  }

  private fun decode(path: String): DecodedAudio {
    val samples = FloatArrayAccumulator()
    var info: AudioStreamInfo? = null
    JvmAudioFileReader().streamAudioFile(
      path = path,
      onInfo = { streamInfo -> info = streamInfo },
      onSamples = samples::append,
    )
    val streamInfo = info ?: error("No audio stream information was decoded.")
    return DecodedAudio(samples.toArray(), streamInfo)
  }

  private fun collectInputFiles(paths: List<String>): List<File> {
    val files = LinkedHashMap<String, File>()
    for (path in paths) {
      val input = File(path)
      require(input.exists()) { "Input path does not exist: $path" }
      if (input.isDirectory) {
        input
          .walkTopDown()
          .filter { it.isFile && it.isSupportedAudio() }
          .forEach { file -> files[file.canonicalPath] = file }
      } else {
        require(input.isSupportedAudio()) { "Unsupported input format: $path" }
        files[input.canonicalPath] = input
      }
    }
    return files.values.sortedBy { it.path }
  }

  private fun File.isSupportedAudio(): Boolean {
    val extension = extension.lowercase()
    return extension == "wav" || extension == "wave" || extension == "mp3"
  }

  private fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
      val digestInput = DigestInputStream(input, digest)
      val buffer = ByteArray(64 * 1024)
      while (true) {
        val count = digestInput.read(buffer)
        if (count < 0) break
      }
    }
    return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
  }

  private fun parseArgs(args: Array<String>): ParsedArgs? {
    if (args.any { it == "--help" || it == "-h" }) {
      println(
        "$USAGE\nYAMNet model assets download on first run; audio files remain local. " +
          "Output is a prototype candidate list; review the JSONL evidence for missed shakuhachi recordings.",
      )
      return null
    }

    var outputPath = "screening-report.jsonl"
    var modelPath: String? = null
    var candidateThreshold = 0.05f
    var filter: ScreeningOutcome? = null
    val inputPaths = ArrayList<String>()
    var index = 0
    while (index < args.size) {
      when (val argument = args[index]) {
        "--output" -> outputPath = args.getOrNull(++index) ?: return printUsage("Missing value for --output.")
        "--model" -> modelPath = args.getOrNull(++index) ?: return printUsage("Missing value for --model.")
        "--candidate-threshold" -> {
          candidateThreshold = args.getOrNull(++index)?.toFloatOrNull() ?: return printUsage("Invalid --candidate-threshold.")
          if (candidateThreshold !in 0f..1f) return printUsage("--candidate-threshold must be between 0 and 1.")
        }

        "--filter" -> {
          filter = parseOutcome(args.getOrNull(++index) ?: return printUsage("Missing value for --filter."))
            ?: return printUsage("--filter must be solo_likely, mixed, or uncertain.")
        }

        else -> {
          if (argument.startsWith("--")) return printUsage("Unknown option: $argument")
          inputPaths.add(argument)
        }
      }
      index++
    }
    if (inputPaths.isEmpty()) return printUsage("Provide at least one audio file or directory.")
    return ParsedArgs(outputPath, modelPath, candidateThreshold, filter, inputPaths)
  }

  private fun parseOutcome(value: String): ScreeningOutcome? =
    when (value.lowercase()) {
      "solo_likely" -> ScreeningOutcome.SOLO_LIKELY
      "mixed" -> ScreeningOutcome.MIXED
      "uncertain" -> ScreeningOutcome.UNCERTAIN
      else -> null
    }

  private fun ScreeningOutcome.serializedName(): String =
    when (this) {
      ScreeningOutcome.SOLO_LIKELY -> "solo_likely"
      ScreeningOutcome.MIXED -> "mixed"
      ScreeningOutcome.UNCERTAIN -> "uncertain"
    }

  private fun printUsage(error: String): Nothing? {
    System.err.println(error)
    System.err.println(USAGE)
    return null
  }

  private data class ParsedArgs(
    val outputPath: String,
    val modelPath: String?,
    val candidateThreshold: Float,
    val filter: ScreeningOutcome?,
    val inputPaths: List<String>,
  )

  private data class DecodedAudio(
    val samples: FloatArray,
    val info: AudioStreamInfo,
  )

  private class FloatArrayAccumulator {
    private var buffer = FloatArray(32_768)
    private var size = 0

    fun append(samples: FloatArray) {
      val requiredSize = size + samples.size
      if (requiredSize > buffer.size) {
        var capacity = buffer.size
        while (capacity < requiredSize) capacity *= 2
        buffer = buffer.copyOf(capacity)
      }
      samples.copyInto(buffer, size)
      size = requiredSize
    }

    fun toArray(): FloatArray = buffer.copyOf(size)
  }
}
