package com.shaku.hero.audio

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.nio.FloatBuffer
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

internal data class AudioEventScore(
  val label: String,
  val score: Float,
)

internal data class AudioEventEvidence(
  val wind: Float,
  val flute: Float,
  val voice: Float,
  val pluckedStrings: Float,
  val percussion: Float,
  val ensemble: Float,
  val topEvents: List<AudioEventScore>,
)

internal class YamnetAudioEventClassifier private constructor(
  private val environment: OrtEnvironment,
  private val session: OrtSession,
  private val inputName: String,
  private val classNames: List<String>,
) : AudioWindowClassifier {
  override val modelVersion: String = "YAMNet AudioSet ONNX f25b741c"

  override fun classify(
    samples: FloatArray,
    offset: Int,
    length: Int,
  ): AudioEventEvidence {
    require(offset >= 0 && length > 0 && offset + length <= samples.size)

    val paddedSamples =
      if (length >= MINIMUM_INPUT_SAMPLES) {
        null
      } else {
        FloatArray(MINIMUM_INPUT_SAMPLES).also { samples.copyInto(it, 0, offset, offset + length) }
      }
    val inputSamples = paddedSamples ?: samples
    val inputOffset = if (paddedSamples == null) offset else 0
    val inputLength = maxOf(length, MINIMUM_INPUT_SAMPLES)
    val inputBuffer = FloatBuffer.wrap(inputSamples, inputOffset, inputLength)
    val inputTensor = OnnxTensor.createTensor(environment, inputBuffer, longArrayOf(inputLength.toLong()))

    inputTensor.use {
      session.run(mapOf(inputName to inputTensor)).use { result ->
        @Suppress("UNCHECKED_CAST")
        val frames = result.get(0).value as Array<FloatArray>
        val classScores = FloatArray(classNames.size)
        for (frame in frames) {
          for (classIndex in classScores.indices) {
            if (classIndex < frame.size && frame[classIndex] > classScores[classIndex]) {
              classScores[classIndex] = frame[classIndex]
            }
          }
        }

        return AudioEventEvidence(
          wind = classScores.score(WIND_INSTRUMENT),
          flute = classScores.score(FLUTE),
          voice = maxOf(classScores.score(SPEECH), classScores.score(SINGING), classScores.score(CHOIR)),
          pluckedStrings = classScores.score(PLUCKED_STRING),
          percussion = classScores.score(PERCUSSION),
          ensemble = maxOf(classScores.score(ORCHESTRA), classScores.score(STRING_SECTION)),
          topEvents = topEvents(classScores),
        )
      }
    }
  }

  private fun FloatArray.score(classIndex: Int): Float = getOrElse(classIndex) { 0f }

  private fun topEvents(scores: FloatArray): List<AudioEventScore> {
    val topIndices = IntArray(TOP_EVENT_COUNT) { -1 }
    for (classIndex in scores.indices) {
      var insertion = TOP_EVENT_COUNT - 1
      while (insertion >= 0 && (topIndices[insertion] < 0 || scores[classIndex] > scores[topIndices[insertion]])) {
        insertion--
      }
      val destination = insertion + 1
      if (destination < TOP_EVENT_COUNT) {
        for (index in TOP_EVENT_COUNT - 1 downTo destination + 1) {
          topIndices[index] = topIndices[index - 1]
        }
        topIndices[destination] = classIndex
      }
    }

    val events = ArrayList<AudioEventScore>(TOP_EVENT_COUNT)
    for (index in topIndices) {
      if (index >= 0) events.add(AudioEventScore(classNames[index], scores[index]))
    }
    return events
  }

  override fun close() {
    session.close()
  }

  companion object {
    private const val MODEL_REVISION = "f25b741c2f0bdc6d7e6db24b5fddda23347dbafd"
    private const val MODEL_SHA256 = "d3835ffbbd4a1bb3e777f0ca217b5007907f5171dd5d17c4236b95b2af8f908e"
    private const val MINIMUM_INPUT_SAMPLES = 15_360
    private const val TOP_EVENT_COUNT = 5
    private const val MODEL_URL =
      "https://huggingface.co/audiomagic/yamnet-onnx/resolve/$MODEL_REVISION/yamnet.onnx"
    private const val CLASS_MAP_URL =
      "https://huggingface.co/audiomagic/yamnet-onnx/resolve/$MODEL_REVISION/yamnet_class_map.csv"
    private const val WIND_INSTRUMENT = 190
    private const val FLUTE = 191
    private const val SPEECH = 0
    private const val SINGING = 24
    private const val CHOIR = 25
    private const val PLUCKED_STRING = 134
    private const val PERCUSSION = 156
    private const val ORCHESTRA = 179
    private const val STRING_SECTION = 185

    fun load(modelPath: String? = null): YamnetAudioEventClassifier {
      val cacheDirectory = File(System.getProperty("user.home"), ".cache/shaku-hero/yamnet-f25b741c")
      val modelFile = modelPath?.let(::File) ?: File(cacheDirectory, "yamnet.onnx")
      val classMapFile = File(cacheDirectory, "yamnet_class_map.csv")
      cacheDirectory.mkdirs()
      if (modelPath == null) downloadVerifiedModel(modelFile)
      if (!classMapFile.isFile) downloadFile(CLASS_MAP_URL, classMapFile)

      val classNames = readClassNames(classMapFile)
      require(classNames.size == 521) { "YAMNet class map must contain 521 entries." }
      val environment = OrtEnvironment.getEnvironment()
      var session: OrtSession? = null
      try {
        val options = OrtSession.SessionOptions()
        val threadCount = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
        options.setIntraOpNumThreads(threadCount)
        options.use {
          session = environment.createSession(modelFile.absolutePath, options)
        }
        val loadedSession = session ?: error("YAMNet session was not created.")
        val inputName = loadedSession.inputNames.singleOrNull() ?: error("Expected one YAMNet waveform input.")
        return YamnetAudioEventClassifier(environment, loadedSession, inputName, classNames)
      } catch (exception: Exception) {
        session?.close()
        throw exception
      }
    }

    private fun downloadVerifiedModel(modelFile: File) {
      if (modelFile.isFile && sha256(modelFile) == MODEL_SHA256) return
      modelFile.parentFile?.mkdirs()
      downloadFile(MODEL_URL, modelFile, MODEL_SHA256)
    }

    private fun downloadFile(
      url: String,
      destination: File,
      expectedSha256: String? = null,
    ) {
      val temporaryFile = File(destination.parentFile, "${destination.name}.download")
      val connection = URI(url).toURL().openConnection() as HttpURLConnection
      connection.connectTimeout = 30_000
      connection.readTimeout = 60_000
      try {
        connection.instanceFollowRedirects = true
        connection.connect()
        require(connection.responseCode in 200..299) {
          "Model download failed with HTTP ${connection.responseCode}: $url"
        }
        BufferedInputStream(connection.inputStream).use { input ->
          BufferedOutputStream(temporaryFile.outputStream()).use { output ->
            val buffer = ByteArray(DOWNLOAD_BUFFER_SIZE)
            while (true) {
              val count = input.read(buffer)
              if (count < 0) break
              output.write(buffer, 0, count)
            }
          }
        }
        if (expectedSha256 != null) {
          require(sha256(temporaryFile) == expectedSha256) { "Downloaded YAMNet model failed SHA-256 verification." }
        }
        try {
          Files.move(temporaryFile.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: Exception) {
          Files.move(temporaryFile.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
      } catch (exception: Exception) {
        temporaryFile.delete()
        throw IllegalStateException("Unable to prepare YAMNet model asset from $url", exception)
      } finally {
        connection.disconnect()
      }
    }

    private fun sha256(file: File): String {
      val digest = MessageDigest.getInstance("SHA-256")
      file.inputStream().buffered().use { input ->
        val buffer = ByteArray(DOWNLOAD_BUFFER_SIZE)
        while (true) {
          val count = input.read(buffer)
          if (count < 0) break
          digest.update(buffer, 0, count)
        }
      }
      return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
    }

    private fun readClassNames(file: File): List<String> = file.readLines().drop(1).map { line -> parseCsvFields(line).last() }

    private fun parseCsvFields(line: String): List<String> {
      val fields = ArrayList<String>(3)
      val field = StringBuilder()
      var quoted = false
      var index = 0
      while (index < line.length) {
        val character = line[index]
        when {
          character == '\"' && quoted && index + 1 < line.length && line[index + 1] == '\"' -> {
            field.append('\"')
            index++
          }

          character == '\"' -> quoted = !quoted
          character == ',' && !quoted -> {
            fields.add(field.toString())
            field.setLength(0)
          }

          else -> field.append(character)
        }
        index++
      }
      fields.add(field.toString())
      return fields
    }

    private const val DOWNLOAD_BUFFER_SIZE = 64 * 1024
  }
}
