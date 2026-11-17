package com.shaku.hero.screening

import com.shaku.hero.data.AudioFileReader
import com.shaku.hero.data.JvmAudioFileReader
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

private const val SCREENING_USAGE =
  "Usage: screeningCli --manifest PATH [--outcome solo-likely|mixed|uncertain] INPUT..."

object ScreeningCli {
  @JvmStatic
  fun main(args: Array<String>) {
    val exitCode = run(args.toList(), JvmAudioFileReader(), { YamnetAudioEventClassifier() }, System.out, System.err)
    if (exitCode != 0) kotlin.system.exitProcess(exitCode)
  }

  internal fun run(
    args: List<String>,
    audioFileReader: AudioFileReader,
    classifierFactory: () -> AudioEventClassifier,
    output: Appendable,
    errorOutput: Appendable,
  ): Int {
    if (args.any { it == "--help" || it == "-h" }) {
      output.append(SCREENING_USAGE).append('\n')
      output.append("Each input is recorded in the manifest; --outcome filters console results only.\n")
      return 0
    }

    val options =
      try {
        parseOptions(args)
      } catch (error: IllegalArgumentException) {
        errorOutput.append("${error.message}\n").append(SCREENING_USAGE).append('\n')
        return 2
      }
    val manifestPath = options.manifest.toAbsolutePath().normalize()
    if (options.inputs.any { pathsReferToSameFile(it.toAbsolutePath().normalize(), manifestPath) }) {
      errorOutput.append("The manifest path must not refer to an input file.\n")
      return 2
    }

    val existingEntries =
      try {
        ScreeningManifest.readExisting(manifestPath)
      } catch (error: Exception) {
        errorOutput.append("Cannot read screening manifest: ${errorMessage(error)}\n")
        return 2
      }

    val loader = AudioFileLoader(audioFileReader)
    val items = ArrayList<ScreeningManifestItem>(options.inputs.size)
    var classifier: AudioEventClassifier? = null
    var analyzer: AudioScreeningAnalyzer? = null
    var classifierInitializationError: String? = null
    var errorCount = 0
    try {
      for (input in options.inputs) {
        val path = input.toAbsolutePath().normalize()
        var contentHash: String? = null
        try {
          require(Files.isRegularFile(path)) { "Input is not a readable regular file." }
          contentHash = sha256(path)
          val samples16k = loader.readMono16k(path)
          if (analyzer == null) {
            val priorError = classifierInitializationError
            if (priorError != null) throw IllegalStateException(priorError)
            try {
              classifier = classifierFactory()
              analyzer = AudioScreeningAnalyzer(checkNotNull(classifier))
            } catch (error: Exception) {
              classifierInitializationError = errorMessage(error)
              throw IllegalStateException(classifierInitializationError, error)
            }
          }
          val result = checkNotNull(analyzer).analyze(samples16k, contentHash)
          items.add(ScreeningManifestItem(path.toString(), contentHash, result, null))
        } catch (error: Exception) {
          val message = errorMessage(error)
          errorCount++
          items.add(ScreeningManifestItem(path.toString(), contentHash, null, message))
          errorOutput.append("${escapeConsolePath(path.toString())}: $message\n")
        }
      }
    } finally {
      try {
        (classifier as? AutoCloseable)?.close()
      } catch (error: Exception) {
        errorCount++
        errorOutput.append("Could not close screening model: ${errorMessage(error)}\n")
      }
    }

    val manifestEntryCount =
      try {
        ScreeningManifest.write(manifestPath, existingEntries, items)
      } catch (error: Exception) {
        errorOutput.append("Cannot write screening manifest: ${errorMessage(error)}\n")
        return 2
      }

    var displayedCount = 0
    for (item in items) {
      val result = item.result ?: continue
      if (options.outcomeFilter == null || result.decision == options.outcomeFilter) {
        output.append("${result.decision.toOutputLabel()}\t${escapeConsolePath(item.path)}\n")
        displayedCount++
      }
    }
    output.append(
      "Processed ${items.size} input(s); displayed $displayedCount result(s); manifest contains $manifestEntryCount keyed entries: " +
        "${escapeConsolePath(manifestPath.toString())}\n",
    )
    if (options.outcomeFilter != null) {
      output.append("Outcome filtering affects console output only; every input remains in the manifest.\n")
    }
    return if (errorCount == 0) 0 else 1
  }

  private fun parseOptions(args: List<String>): ScreeningOptions {
    var manifest: Path? = null
    var outcomeFilter: ScreeningDecision? = null
    val inputs = ArrayList<Path>()
    var parseOptions = true
    var index = 0
    while (index < args.size) {
      val argument = args[index]
      if (parseOptions && argument == "--") {
        parseOptions = false
        index++
        continue
      }
      when {
        parseOptions && argument == "--manifest" -> {
          require(manifest == null) { "--manifest may be specified only once." }
          index++
          require(index < args.size) { "--manifest requires a path." }
          manifest = Path.of(args[index])
        }

        parseOptions && argument == "--outcome" -> {
          require(outcomeFilter == null) { "--outcome may be specified only once." }
          index++
          require(index < args.size) { "--outcome requires a result label." }
          outcomeFilter = parseOutcome(args[index])
        }

        parseOptions && argument.startsWith('-') -> throw IllegalArgumentException("Unknown option: $argument")
        else -> inputs.add(Path.of(argument))
      }
      index++
    }
    require(manifest != null) { "--manifest is required." }
    require(inputs.isNotEmpty()) { "At least one input file is required." }
    return ScreeningOptions(inputs, manifest, outcomeFilter)
  }

  private fun parseOutcome(value: String): ScreeningDecision =
    when (value.lowercase()) {
      "solo-likely" -> ScreeningDecision.SOLO_LIKELY
      "mixed" -> ScreeningDecision.MIXED
      "uncertain" -> ScreeningDecision.UNCERTAIN
      else -> throw IllegalArgumentException("Unsupported outcome '$value'; use solo-likely, mixed, or uncertain.")
    }

  private fun sha256(path: Path): String {
    val digest = MessageDigest.getInstance("SHA-256")
    Files.newInputStream(path).use { input ->
      val buffer = ByteArray(64 * 1024)
      while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        digest.update(buffer, 0, count)
      }
    }
    return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
  }

  private fun pathsReferToSameFile(
    first: Path,
    second: Path,
  ): Boolean {
    if (first == second) return true
    if (!Files.exists(first) || !Files.exists(second)) return false
    return Files.isSameFile(first, second)
  }

  private fun errorMessage(error: Exception): String =
    error.message?.replace('\n', ' ')?.takeIf { it.isNotBlank() } ?: error::class.simpleName.orEmpty()

  private fun escapeConsolePath(path: String): String = path.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n")

  private data class ScreeningOptions(
    val inputs: List<Path>,
    val manifest: Path,
    val outcomeFilter: ScreeningDecision?,
  )
}
