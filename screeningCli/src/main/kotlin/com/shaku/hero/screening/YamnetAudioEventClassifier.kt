package com.shaku.hero.screening

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.InputStream
import java.net.URL
import java.nio.FloatBuffer
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

private const val YAMNET_MODEL_VERSION = "YAMNet-AudioSet-ONNX-f25b741c"
private const val YAMNET_MODEL_SHA256 = "d3835ffbbd4a1bb3e777f0ca217b5007907f5171dd5d17c4236b95b2af8f908e"
private const val YAMNET_MODEL_URL =
  "https://huggingface.co/audiomagic/yamnet-onnx/resolve/f25b741c2f0bdc6d7e6db24b5fddda23347dbafd/yamnet.onnx"
private const val YAMNET_WAVEFORM_INPUT = "waveform"
private const val MAX_MODEL_BYTES = 20_000_000L

/** Runs the generic AudioSet model; its scores are evidence, not calibrated probabilities. */
class YamnetAudioEventClassifier(
  modelPath: Path = YamnetModelCache.resolve(),
) : AudioEventClassifier,
  AutoCloseable {
  private val environment = OrtEnvironment.getEnvironment()
  private val session: OrtSession

  override val modelVersion: String = YAMNET_MODEL_VERSION

  init {
    val options = OrtSession.SessionOptions()
    session =
      try {
        environment.createSession(modelPath.toString(), options)
      } finally {
        options.close()
      }
  }

  override fun classifyWindow(samples: FloatArray): AudioEventScores {
    require(samples.size == 15_360) { "YAMNet windows must contain 15,360 mono samples at 16 kHz." }
    val input = OnnxTensor.createTensor(environment, FloatBuffer.wrap(samples), longArrayOf(samples.size.toLong()))
    return input.use {
      session.run(mapOf(YAMNET_WAVEFORM_INPUT to input)).use { output ->
        val scores = (output[0].value as Array<FloatArray>).single()
        require(scores.size == 521) { "YAMNet must return 521 AudioSet class scores." }
        AudioEventScores(
          flute = scores[191],
          windInstrument = scores[190],
          singing = scores[24],
          speech = scores[0],
          pluckedStringInstrument = scores[134],
          percussion = scores[156],
          music = scores[132],
        )
      }
    }
  }

  override fun close() {
    session.close()
  }
}

private object YamnetModelCache {
  private val modelPath: Path by lazy {
    Path.of(System.getProperty("user.home"), ".cache", "shaku-hero", "yamnet", YAMNET_MODEL_VERSION, "yamnet.onnx")
  }

  fun resolve(): Path {
    if (Files.exists(modelPath) && hasPinnedChecksum(modelPath)) return modelPath
    Files.createDirectories(modelPath.parent)
    val temporaryPath = Files.createTempFile(modelPath.parent, "yamnet-", ".download")
    try {
      openPinnedModelStream().use { input ->
        Files.newOutputStream(temporaryPath).use { output ->
          val buffer = ByteArray(64 * 1024)
          var totalBytes = 0L
          while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            totalBytes += count
            require(totalBytes <= MAX_MODEL_BYTES) { "Downloaded YAMNet model exceeds the 20 MB size limit." }
            output.write(buffer, 0, count)
          }
        }
      }
      require(hasPinnedChecksum(temporaryPath)) { "Downloaded YAMNet model failed SHA-256 verification." }
      try {
        Files.move(temporaryPath, modelPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
      } catch (_: AtomicMoveNotSupportedException) {
        Files.move(temporaryPath, modelPath, StandardCopyOption.REPLACE_EXISTING)
      }
      return modelPath
    } finally {
      Files.deleteIfExists(temporaryPath)
    }
  }

  private fun openPinnedModelStream(): InputStream {
    val connection = URL(YAMNET_MODEL_URL).openConnection()
    connection.connectTimeout = 15_000
    connection.readTimeout = 60_000
    return connection.getInputStream()
  }

  private fun hasPinnedChecksum(path: Path): Boolean {
    val digest = MessageDigest.getInstance("SHA-256")
    Files.newInputStream(path).use { input ->
      val buffer = ByteArray(64 * 1024)
      while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        digest.update(buffer, 0, count)
      }
    }
    return digest.digest().joinToString("") { byte -> "%02x".format(byte) } == YAMNET_MODEL_SHA256
  }
}
