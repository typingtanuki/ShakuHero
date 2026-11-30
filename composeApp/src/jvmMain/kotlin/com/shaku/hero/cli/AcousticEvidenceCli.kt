package com.shaku.hero.cli

import com.shaku.hero.audio.AudioTranscriptionAnalysisGeometry
import com.shaku.hero.audio.PyinPitchDetector
import com.shaku.hero.data.AudioResourceLimits
import com.shaku.hero.data.AudioSampleAccumulator
import com.shaku.hero.data.AudioStreamInfo
import com.shaku.hero.data.JvmAudioFileReader
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.security.MessageDigest
import java.util.concurrent.CancellationException
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import kotlin.math.roundToInt

/** Offline research baseline: raw custom pYIN, with no score or pitch-table consultation. */
object AcousticEvidenceCli {
  private const val USAGE = "Usage: acoustic-evidence --requests <manifest.jsonl> --output <predictions.jsonl>"
  private val json = Json { encodeDefaults = true }

  @JvmStatic
  fun main(args: Array<String>) {
    kotlin.system.exitProcess(run(args))
  }

  internal fun run(args: Array<String>): Int {
    if (args.contentEquals(arrayOf("--help")) || args.contentEquals(arrayOf("-h"))) {
      println(USAGE)
      return 0
    }
    return try {
      require(args.size == 4) { USAGE }
      val options = args.toList().chunked(2)
      require(options.map { it[0] }.toSet() == setOf("--requests", "--output")) { USAGE }
      val requests = File(options.single { it[0] == "--requests" }[1]).canonicalFile
      val output = File(options.single { it[0] == "--output" }[1]).canonicalFile
      require(requests != output) { "Requests and output must be different files." }
      require(!Files.exists(output.toPath(), LinkOption.NOFOLLOW_LINKS)) { "Output already exists: $output" }
      require(output.parentFile.isDirectory) { "Output directory must already exist." }
      require(!isInsideRepository(output)) { "Private predictions must be written outside a repository." }
      val records = readRequests(requests)
      val temporary = Files.createTempFile(output.parentFile.toPath(), ".acoustic-evidence-", ".tmp")
      try {
        Files.newBufferedWriter(temporary, Charsets.UTF_8).use { writer ->
          for (record in records) {
            val started = System.nanoTime()
            require(sha256(record.audio) == record.audioSha256.lowercase()) { "Audio SHA-256 mismatch for ${record.id}" }
            val decoded = decode(record.audio)
            val frames = analyzeSamples(decoded.samples, decoded.sampleRate, decoded.sampleCount)
            val prediction =
              Prediction(
                id = record.id,
                audio_sha256 = record.audioSha256,
                sample_rate = decoded.sampleRate,
                duration_s = decoded.sampleCount.toDouble() / decoded.sampleRate,
                runtime_s = (System.nanoTime() - started) / 1_000_000_000.0,
                frames = frames,
              )
            writer.appendLine(json.encodeToString(prediction))
          }
        }
        // A same-directory hard link publishes the complete file atomically and refuses any existing target.
        // Unlike ATOMIC_MOVE, it cannot silently replace a target created by another process.
        Files.createLink(output.toPath(), temporary)
      } finally {
        Files.deleteIfExists(temporary)
      }
      System.err.println("Exported ${records.size} recordings: raw custom pYIN baseline; no score consulted.")
      0
    } catch (exception: Exception) {
      System.err.println("Acoustic evidence export failed: ${exception.message}")
      1
    }
  }

  @Serializable
  internal data class Frame(
    val time_s: Double,
    val hz: Float?,
    val confidence: Float,
  )

  @Serializable
  private data class Prediction(
    val id: String,
    val audio_sha256: String,
    val sample_rate: Int,
    val duration_s: Double,
    val runtime_s: Double,
    val frames: List<Frame>,
    val baseline: String = "raw-custom-pyin",
    val score_consulted: Boolean = false,
    val confidence_semantics: String = "selected-candidate-periodicity-evidence-not-calibrated-accuracy",
  )

  internal fun analyzeSamples(
    samples: FloatArray,
    sampleRate: Int,
    sampleCount: Int = samples.size,
  ): List<Frame> {
    require(sampleCount in 0..samples.size)
    require(sampleRate > 0) { "Sample rate must be positive." }
    val geometry = AudioTranscriptionAnalysisGeometry
    val frameSize =
      (geometry.FRAME_SIZE_SAMPLES * sampleRate.toDouble() / geometry.REFERENCE_SAMPLE_RATE)
        .roundToInt()
        .coerceAtLeast(128)
    val hopSize =
      (geometry.HOP_SIZE_SAMPLES * sampleRate.toDouble() / geometry.REFERENCE_SAMPLE_RATE)
        .roundToInt()
        .coerceAtLeast(1)
    return PyinPitchDetector(frameSizeSamples = frameSize)
      .analyze(samples, sampleRate, hopSize, sampleCount = sampleCount)
      .map { frame ->
        val actualLength = minOf(frameSize, sampleCount - frame.startSample)
        Frame(
          time_s = (frame.startSample + actualLength / 2.0) / sampleRate,
          hz = frame.selected.pitchHz,
          confidence = frame.selected.periodicityEvidence,
        )
      }
  }

  private data class Request(
    val id: String,
    val audio: File,
    val audioSha256: String,
  )

  private fun readRequests(file: File): List<Request> {
    val ids = HashSet<String>()
    val records = ArrayList<Request>()
    file.useLines(Charsets.UTF_8) { lines ->
      lines.forEachIndexed { index, line ->
        require(line.isNotBlank()) { "Empty manifest record at line ${index + 1}" }
        val record = json.parseToJsonElement(line) as? JsonObject ?: error("Expected object at line ${index + 1}")

        fun string(key: String): String {
          val value = record[key] as? JsonPrimitive
          require(value != null && value.isString && value.content.isNotBlank()) { "Missing string $key at line ${index + 1}" }
          return value.content
        }
        val id = string("id")
        require(ids.add(id)) { "Duplicate id: $id" }
        val audio = File(string("audio"))
        require(audio.isAbsolute && audio.isFile) { "Audio must be an existing absolute file: $audio" }
        val hash = string("audio_sha256")
        require(hash.matches(Regex("[0-9a-fA-F]{64}"))) { "Invalid audio_sha256 for $id" }
        records.add(Request(id, audio, hash))
      }
    }
    require(records.isNotEmpty()) { "Manifest contains no requests." }
    return records
  }

  internal data class DecodedAudio(
    val samples: FloatArray,
    val sampleRate: Int,
    val sampleCount: Int,
  )

  private fun decode(file: File): DecodedAudio {
    if (file.extension.equals("wav", ignoreCase = true) || file.extension.equals("wave", ignoreCase = true)) {
      return decodeWave(file)
    }
    val ensureActive = {
      if (Thread.currentThread().isInterrupted) throw CancellationException("Audio evidence analysis was interrupted.")
    }
    var sampleRate = 0
    var accumulator: AudioSampleAccumulator? = null
    var info: AudioStreamInfo? = null
    JvmAudioFileReader().streamAudioFileCancellable(
      path = file.path,
      onInfo = { streamInfo ->
        require(streamInfo.sampleRate > 0 && (sampleRate == 0 || sampleRate == streamInfo.sampleRate)) {
          "Invalid or changing sample rate."
        }
        info = streamInfo
        sampleRate = streamInfo.sampleRate
        accumulator = AudioSampleAccumulator(streamInfo.expectedMonoSampleCount())
      },
      onSamples = { chunk ->
        ensureActive()
        checkNotNull(accumulator) { "Audio decoder emitted samples before stream metadata." }.append(chunk)
      },
      ensureActive = ensureActive,
    )
    ensureActive()
    require(sampleRate > 0) { "No audio samples decoded from $file" }
    val decoded = checkNotNull(accumulator).finish()
    require(decoded.sampleCount > 0) { "No audio samples decoded from $file" }
    return DecodedAudio(decoded.samples, checkNotNull(info).sampleRate, decoded.sampleCount)
  }

  internal fun decodeWave(file: File): DecodedAudio =
    AudioSystem.getAudioInputStream(file).use { source ->
      val rate = source.format.sampleRate.roundToInt()
      val channels = source.format.channels
      require(rate > 0 && source.format.sampleRate == rate.toFloat() && channels > 0) { "Invalid WAV sample format." }
      val format = AudioFormat(rate.toFloat(), 16, channels, true, false)
      AudioSystem.getAudioInputStream(format, source).use { decoded ->
        val declaredFrames = source.frameLength
        val initialCapacity =
          if (declaredFrames == AudioSystem.NOT_SPECIFIED.toLong()) {
            4_096
          } else {
            require(declaredFrames in 0L..AudioResourceLimits.MAX_DECODED_AUDIO_SAMPLE_COUNT.toLong()) {
              AudioResourceLimits.MAX_DECODED_AUDIO_ERROR
            }
            declaredFrames.toInt()
          }
        var samples = FloatArray(initialCapacity)
        var count = 0
        val buffer = ByteArray(4_096 * format.frameSize)
        while (true) {
          if (Thread.currentThread().isInterrupted) throw CancellationException("Audio evidence analysis was interrupted.")
          val bytes = decoded.read(buffer)
          if (bytes < 0) break
          val frames = bytes / format.frameSize
          val required = count.toLong() + frames
          require(required <= AudioResourceLimits.MAX_DECODED_AUDIO_SAMPLE_COUNT) {
            AudioResourceLimits.MAX_DECODED_AUDIO_ERROR
          }
          if (required > samples.size) {
            var capacity = samples.size.coerceAtLeast(4_096)
            while (capacity < required) {
              capacity =
                maxOf(capacity.toLong() * 2L, required)
                  .coerceAtMost(AudioResourceLimits.MAX_DECODED_AUDIO_SAMPLE_COUNT.toLong())
                  .toInt()
            }
            samples = samples.copyOf(capacity)
          }
          for (frame in 0 until frames) {
            var sum = 0f
            for (channel in 0 until channels) {
              val index = frame * format.frameSize + channel * 2
              sum += ((buffer[index].toInt() and 0xff) or (buffer[index + 1].toInt() shl 8)).toFloat()
            }
            samples[count++] = sum / (32768f * channels)
          }
        }
        require(count > 0) { "No audio samples decoded from $file" }
        DecodedAudio(samples, rate, count)
      }
    }

  private fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().buffered().use { input ->
      val buffer = ByteArray(64 * 1024)
      while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        digest.update(buffer, 0, count)
      }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
  }

  private fun isInsideRepository(file: File): Boolean =
    generateSequence(file.parentFile) { it.parentFile }.any { File(it, ".git").exists() }
}
