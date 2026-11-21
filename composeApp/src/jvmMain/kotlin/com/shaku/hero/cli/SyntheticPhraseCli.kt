package com.shaku.hero.cli

import com.shaku.hero.audio.ShakuhachiSoundModel
import com.shaku.hero.audio.ToneGenerator
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.security.MessageDigest
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Dry oscillator references, not measured acoustic truth or a physical fingering simulation. */
object SyntheticPhraseCli {
  private const val USAGE = "Usage: synthetic-phrase --requests <requests.jsonl> --output <rendered.jsonl>"
  private const val GUIDE_RELEASE_S = 0.15
  private val json = Json { encodeDefaults = true }
  private val privatePermissions = PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"))

  @JvmStatic
  fun main(args: Array<String>) {
    kotlin.system.exitProcess(run(args))
  }

  internal fun run(args: Array<String>): Int {
    if (args.contentEquals(arrayOf("--help")) || args.contentEquals(arrayOf("-h"))) {
      println(USAGE)
      return 0
    }
    val staged = ArrayList<Publication>()
    val published = ArrayList<Path>()
    return try {
      require(args.size == 4) { USAGE }
      val options = args.toList().chunked(2)
      require(options.map { it[0] }.toSet() == setOf("--requests", "--output")) { USAGE }
      val requests = File(options.single { it[0] == "--requests" }[1]).canonicalFile
      require(requests.isFile) { "Requests must be an existing file." }
      val output = privateOutput(options.single { it[0] == "--output" }[1])
      val records = readRequests(requests, output)
      val reportTemporary = temporary(output)
      staged.add(Publication(reportTemporary, output.toPath()))
      Files.newBufferedWriter(reportTemporary, Charsets.UTF_8).use { writer ->
        for (record in records) {
          val audio = File(record.audio_output).canonicalFile
          val audioTemporary = temporary(audio)
          staged.add(Publication(audioTemporary, audio.toPath()))
          val rendered = render(record)
          writeWave(audioTemporary, rendered.samples, record.sample_rate)
          val result =
            RenderedRecord(
              id = record.id,
              renderer = record.renderer,
              sample_rate = record.sample_rate,
              duration_s = rendered.samples.size.toDouble() / record.sample_rate,
              audio = audio.path,
              audio_sha256 = sha256(audioTemporary),
              frames = rendered.frames,
              events = record.events,
              metadata =
                Metadata(
                  unknown_reference_centers_s = rendered.unknownReferenceCentersS,
                  unknown_reference_center_count = rendered.unknownReferenceCentersS.size,
                  guide_release_s = if (record.renderer == "guide") GUIDE_RELEASE_S else null,
                ),
            )
          writer.appendLine(json.encodeToString(result))
        }
      }
      // Publish the report last. Hard links cannot overwrite a concurrently created target.
      for (index in 1 until staged.size) publish(staged[index], published)
      publish(staged[0], published)
      0
    } catch (exception: Exception) {
      for (path in published) Files.deleteIfExists(path)
      System.err.println("Synthetic rendering failed: ${exception.message}")
      1
    } finally {
      for (publication in staged) Files.deleteIfExists(publication.temporary)
    }
  }

  @Serializable
  internal data class Event(
    val onset_s: Double,
    val offset_s: Double,
    val hz: Double,
    val volume: Double = 0.5,
    val bend_start_cents: Double = 0.0,
    val bend_end_cents: Double = 0.0,
    val vibrato_cents: Double = 0.0,
    val vibrato_rate_hz: Double = 5.0,
  )

  @Serializable
  internal data class Request(
    val id: String,
    val renderer: String,
    val sample_rate: Int,
    val duration_s: Double,
    val events: List<Event>,
    val audio_output: String,
  )

  @Serializable
  internal data class Frame(
    val time_s: Double,
    val hz: Double?,
  )

  @Serializable
  private data class Metadata(
    val unknown_reference_centers_s: List<Double>,
    val unknown_reference_center_count: Int,
    val unknown_reference_reason: String =
      "multiple-unequal-sounding-oscillator-frequencies;" +
        "centers-omitted-from-frames-not-labeled-unvoiced",
    val reference_kind: String = "dry-renderer-oscillator-not-independent-acoustic-measurement",
    val frame_clock: String = "center-sample-of-nonoverlapping-rounded-10ms-blocks; time_s=sample_index/sample_rate",
    val event_clock: String = "onset-and-offset-ceil-to-sample; offset-exclusive; duration-rounded-to-sample",
    val modulation_clock: String =
      "event-local-source-sample; linear-bend-and-sinusoidal-vibrato;" +
        " held-at-last-active-value-during-release",
    val guide_policy: String =
      "one-continuously-active-ToneGenerator-per-command; no-wall-clock-deactivation;" +
        " native-attack-and-decay; external-linear-150ms-release",
    val harmonic_policy: String =
      "one-ShakuhachiSoundModel-per-command; native-30ms-attack-and-nominal-80ms-release;" +
        " pressure-one; openness-0.5",
    val gain_policy: String = "event-volume-applied-as-external-linear-gain; voices-summed-and-PCM16-clipped",
    val attack_policy: String = "separate-voice-per-command-preserves-adjacent-same-pitch-attacks-and-natural-release-overlap",
    val null_hz_policy: String = "known-silent-dry-oscillator-support-only; not-amplitude-threshold-or-estimated-F0",
    val release_policy: String = "dry-sounding-release-retained-after-command-offset; clipped-at-request-duration; no-reverb",
    val limitations: String =
      "generic-synthetic-waveforms-do-not-establish-fingering-or-real-instrument-accuracy;" +
        " F0-is-internal-oscillator-state-not-acoustic-estimation;" +
        " harmonic-overtones-may-alias; no-noise-room-or-codec",
    val guide_release_s: Double? = null,
    val harmonic_nominal_release_s: Double = 0.08,
  )

  @Serializable
  private data class RenderedRecord(
    val id: String,
    val renderer: String,
    val sample_rate: Int,
    val duration_s: Double,
    val audio: String,
    val audio_sha256: String,
    val frames: List<Frame>,
    val events: List<Event>,
    val metadata: Metadata,
  )

  internal class RenderedPhrase(
    val samples: FloatArray,
    val frames: List<Frame>,
    val unknownReferenceCentersS: List<Double>,
  )

  private class Publication(
    val temporary: Path,
    val destination: Path,
  )

  private fun readRequests(
    file: File,
    report: File,
  ): List<Request> {
    val ids = HashSet<String>()
    val outputs = hashSetOf(report.path, file.path)
    val records = ArrayList<Request>()
    file.useLines(Charsets.UTF_8) { lines ->
      lines.forEach { line ->
        require(line.isNotBlank()) { "Empty request record." }
        val request = json.decodeFromString<Request>(line)
        validate(request)
        require(ids.add(request.id)) { "Duplicate id: ${request.id}" }
        val audio = privateOutput(request.audio_output)
        require(outputs.add(audio.path)) { "Duplicate or conflicting output: $audio" }
        records.add(request)
      }
    }
    require(records.isNotEmpty()) { "Requests are empty." }
    return records
  }

  private fun validate(request: Request) {
    require(request.id.isNotBlank()) { "Request id must not be blank." }
    require(request.renderer == "guide" || request.renderer == "harmonic") { "Renderer must be guide or harmonic." }
    require(request.sample_rate in 8_000..96_000) { "Sample rate must be 8000..96000 Hz." }
    require(request.duration_s.isFinite() && request.duration_s > 0.0 && request.duration_s <= 120.0) {
      "Duration must be finite and in (0, 120] seconds."
    }
    val samples = (request.duration_s * request.sample_rate).roundToInt()
    require(samples > 0) { "Duration rounds to zero samples." }
    require(request.events.size <= 4096) { "Too many events." }
    var previousOffset = 0.0
    for (event in request.events) {
      require(event.onset_s.isFinite() && event.offset_s.isFinite()) { "Event times must be finite." }
      require(event.onset_s >= previousOffset && event.offset_s > event.onset_s && event.offset_s <= request.duration_s) {
        "Events must be sorted, nonoverlapping command intervals within duration."
      }
      val onset = ceil(event.onset_s * request.sample_rate).toInt()
      val offset = ceil(event.offset_s * request.sample_rate).toInt()
      require(onset < offset && onset < samples && offset <= samples) { "Event must occupy at least one sample within duration." }
      require(event.volume.isFinite() && event.volume in 0.0..1.0) { "Volume must be in [0, 1]." }
      require(event.bend_start_cents.isFinite() && event.bend_start_cents in -2400.0..2400.0) { "Invalid bend start." }
      require(event.bend_end_cents.isFinite() && event.bend_end_cents in -2400.0..2400.0) { "Invalid bend end." }
      require(event.vibrato_cents.isFinite() && event.vibrato_cents in 0.0..200.0) { "Invalid vibrato depth." }
      require(event.vibrato_rate_hz.isFinite() && event.vibrato_rate_hz in 0.0..20.0) { "Invalid vibrato rate." }
      val lower = minOf(event.bend_start_cents, event.bend_end_cents) - event.vibrato_cents
      val upper = maxOf(event.bend_start_cents, event.bend_end_cents) + event.vibrato_cents
      require(event.hz.isFinite() && event.hz * 2.0.pow(lower / 1200.0) >= 50.0) { "Frequency must stay at least 50 Hz." }
      require(event.hz * 2.0.pow(upper / 1200.0) <= request.sample_rate * 0.12) { "Frequency exceeds renderer band limit." }
      previousOffset = event.offset_s
    }
  }

  internal fun render(request: Request): RenderedPhrase {
    validate(request)
    val sampleRate = request.sample_rate
    val samples = FloatArray((request.duration_s * sampleRate).roundToInt())
    val hop = (sampleRate * 0.01).roundToInt()
    val frameCount = (samples.size + hop - 1) / hop
    val centers =
      IntArray(frameCount) { index ->
        val start = index * hop
        start + minOf(hop, samples.size - start) / 2
      }
    val frequencies = DoubleArray(frameCount)
    val guide = request.renderer == "guide"
    val guides = if (guide) Array(request.events.size) { ToneGenerator(sampleRate.toFloat()) } else emptyArray()
    val harmonics = if (!guide) Array(request.events.size) { ShakuhachiSoundModel(sampleRate.toFloat()) } else emptyArray()
    val releaseSamples = (GUIDE_RELEASE_S * sampleRate).roundToInt()
    for (eventIndex in request.events.indices) {
      val event = request.events[eventIndex]
      if (event.volume == 0.0) continue
      val onset = ceil(event.onset_s * sampleRate).toInt()
      val offset = ceil(event.offset_s * sampleRate).toInt()
      val end = if (guide) minOf(samples.size, offset + releaseSamples) else samples.size
      val guideVoice = if (guide) guides[eventIndex] else null
      val harmonicVoice = if (!guide) harmonics[eventIndex] else null
      val bendStep = (event.bend_end_cents - event.bend_start_cents) / (offset - onset)
      val vibratoStep = 2.0 * PI * event.vibrato_rate_hz / sampleRate
      val modulated = bendStep != 0.0 || (event.vibrato_cents > 0.0 && vibratoStep > 0.0)
      val gain = event.volume.toFloat()
      var frequency = (event.hz * 2.0.pow(event.bend_start_cents / 1200.0)).toFloat()
      if (guideVoice != null) {
        // Never deactivate: native deactivation consults MonotonicTime and is unsuitable for offline rendering.
        guideVoice.targetVolume = 1f
        guideVoice.targetFrequency = frequency
        guideVoice.isNoteActive = true
      }
      var frameIndex = onset / hop
      while (frameIndex < frameCount && centers[frameIndex] < onset) frameIndex++
      var sampleIndex = onset
      while (sampleIndex < end) {
        if (modulated && sampleIndex < offset) {
          val local = sampleIndex - onset
          val bend = event.bend_start_cents + bendStep * local
          val vibrato = event.vibrato_cents * sin(vibratoStep * local)
          frequency = (event.hz * 2.0.pow((bend + vibrato) / 1200.0)).toFloat()
          if (guideVoice != null) guideVoice.targetFrequency = frequency
        }
        val value: Float
        val sounding: Boolean
        val actualFrequency: Float
        if (guideVoice != null) {
          val gate = if (sampleIndex < offset) 1.0 else 1.0 - (sampleIndex - offset + 1).toDouble() / releaseSamples
          value = (guideVoice.nextSample() * gate * event.volume).toFloat()
          sounding = gate > 0.0 && guideVoice.renderedEnvelope > 0f
          actualFrequency = guideVoice.renderedFrequencyHz
        } else {
          val voice = requireNotNull(harmonicVoice)
          value = voice.nextSample(frequency, if (sampleIndex < offset) 1f else 0f, 0.5f) * gain
          sounding = voice.renderedEnvelope > 0f
          actualFrequency = voice.renderedFrequencyHz
        }
        samples[sampleIndex] += value
        if (frameIndex < frameCount && sampleIndex == centers[frameIndex]) {
          if (sounding) {
            val existing = frequencies[frameIndex]
            if (existing == 0.0) {
              frequencies[frameIndex] = actualFrequency.toDouble()
            } else if (existing != actualFrequency.toDouble()) {
              frequencies[frameIndex] = -1.0
            }
          }
          frameIndex++
        }
        if (!guide && sampleIndex >= offset && harmonicVoice!!.renderedEnvelope <= 0f) break
        sampleIndex++
      }
    }
    val frames = ArrayList<Frame>(frameCount)
    val unknownCenters = ArrayList<Double>()
    for (index in centers.indices) {
      val time = centers[index].toDouble() / sampleRate
      if (frequencies[index] < 0.0) {
        unknownCenters.add(time)
      } else {
        frames.add(Frame(time, frequencies[index].takeIf { it > 0.0 }))
      }
    }
    return RenderedPhrase(samples, frames, unknownCenters)
  }

  private fun privateOutput(path: String): File {
    val input = File(path)
    require(input.isAbsolute) { "Output must be absolute: $path" }
    require(!Files.exists(input.toPath(), LinkOption.NOFOLLOW_LINKS)) { "Output already exists: $path" }
    val file = input.canonicalFile
    require(file.parentFile.isDirectory) { "Output directory must already exist: $file" }
    require(generateSequence(file.parentFile) { it.parentFile }.none { File(it, ".git").exists() }) {
      "Private synthetic outputs must be outside a repository."
    }
    return file
  }

  private fun temporary(output: File): Path =
    Files.createTempFile(output.parentFile.toPath(), ".synthetic-phrase-", ".tmp", privatePermissions)

  private fun publish(
    publication: Publication,
    published: MutableList<Path>,
  ) {
    Files.createLink(publication.destination, publication.temporary)
    published.add(publication.destination)
  }

  private fun writeWave(
    path: Path,
    samples: FloatArray,
    sampleRate: Int,
  ) {
    val buffer = ByteBuffer.allocate(8192).order(ByteOrder.LITTLE_ENDIAN)
    buffer.put("RIFF".toByteArray(Charsets.US_ASCII))
    buffer.putInt(36 + samples.size * 2)
    buffer.put("WAVEfmt ".toByteArray(Charsets.US_ASCII))
    buffer.putInt(16)
    buffer.putShort(1.toShort())
    buffer.putShort(1.toShort())
    buffer.putInt(sampleRate)
    buffer.putInt(sampleRate * 2)
    buffer.putShort(2.toShort())
    buffer.putShort(16.toShort())
    buffer.put("data".toByteArray(Charsets.US_ASCII))
    buffer.putInt(samples.size * 2)
    Files.newOutputStream(path).use { stream ->
      for (sample in samples) {
        if (buffer.remaining() < 2) {
          stream.write(buffer.array(), 0, buffer.position())
          buffer.clear()
        }
        buffer.putShort((sample.coerceIn(-1f, 1f) * 32767f).roundToInt().toShort())
      }
      stream.write(buffer.array(), 0, buffer.position())
    }
  }

  private fun sha256(path: Path): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(8192)
    Files.newInputStream(path).use { stream ->
      var count = stream.read(buffer)
      while (count >= 0) {
        if (count > 0) digest.update(buffer, 0, count)
        count = stream.read(buffer)
      }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
  }
}
