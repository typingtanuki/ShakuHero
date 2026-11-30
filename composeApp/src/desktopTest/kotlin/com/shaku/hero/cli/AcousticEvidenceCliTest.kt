package com.shaku.hero.cli

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AcousticEvidenceCliTest {
  @Test
  fun delayedAcousticTonesRetainSourceTimesAndRawFrequencyAcrossRates() {
    for (rate in listOf(22_050, 44_100, 48_000)) {
      val samples = tone(rate, 0.65, delayS = 0.2)
      val frames = AcousticEvidenceCli.analyzeSamples(samples, rate)
      val frameSize = (4458 * rate.toDouble() / 48_000).roundToInt().coerceAtLeast(128)
      val hop = (557 * rate.toDouble() / 48_000).roundToInt().coerceAtLeast(1)
      assertEquals((samples.size + hop - 1) / hop, frames.size)
      for ((index, frame) in frames.withIndex()) {
        val start = index * hop
        assertEquals((start + minOf(frameSize, samples.size - start) / 2.0) / rate, frame.time_s, 1e-12)
        assertTrue(frame.confidence in 0f..1f)
      }
      assertEquals(null, frames.first().hz)
      assertTrue(frames.filter { it.time_s < 0.1 }.all { it.hz == null })
      val stable = frames.filter { it.time_s in 0.32..0.5 }
      assertTrue(stable.isNotEmpty())
      stable.forEach { frame ->
        assertTrue(abs(assertNotNull(frame.hz) - 443.7f) < 3f, "Raw acoustic F0 at $rate Hz: $frame")
        assertTrue(frame.confidence > 0.5f)
      }
      assertTrue(frames.last().time_s < samples.size.toDouble() / rate)
    }
  }

  @Test
  fun finalOddPartialFrameUsesItsActualHalfSampleCenter() {
    val frames = AcousticEvidenceCli.analyzeSamples(FloatArray(1025), 44_100)
    assertEquals(3, frames.size)
    assertEquals(1024.5 / 44_100, frames.last().time_s, 1e-12)
    assertEquals(null, frames.last().hz)
    assertEquals(0f, frames.last().confidence)
    assertTrue(AcousticEvidenceCli.analyzeSamples(FloatArray(0), 44_100).isEmpty())
  }

  @Test
  fun exportsMonoDecodedAcousticsAndExplicitNullsWithoutUsingReference() =
    withWorkspace { directory ->
      val audio = File(directory, "tone.wav")
      writeStereoWav(audio, 22_050, tone(22_050, 0.4, delayS = 0.15))
      val manifest = File(directory, "requests.jsonl")
      manifest.writeText(request("recording", audio).toString() + "\n")
      val output = File(directory, "predictions.jsonl")
      assertEquals(0, run(manifest, output))
      val prediction = Json.parseToJsonElement(output.readText().trim()).jsonObject
      assertEquals("recording", prediction.getValue("id").jsonPrimitive.content)
      assertEquals(hash(audio), prediction.getValue("audio_sha256").jsonPrimitive.content)
      assertEquals(22_050, prediction.getValue("sample_rate").jsonPrimitive.int)
      assertEquals(0.4, prediction.getValue("duration_s").jsonPrimitive.double, 1.0 / 22_050)
      assertTrue(prediction.getValue("runtime_s").jsonPrimitive.double >= 0)
      assertEquals("raw-custom-pyin", prediction.getValue("baseline").jsonPrimitive.content)
      assertEquals("false", prediction.getValue("score_consulted").jsonPrimitive.content)
      val frames = prediction.getValue("frames").jsonArray
      assertEquals(JsonNull, frames.first().jsonObject.getValue("hz"))
      assertTrue(
        frames.any { frame ->
          val hz = frame.jsonObject.getValue("hz")
          hz != JsonNull && abs(hz.jsonPrimitive.double - 443.7) < 3
        },
      )
      val original = output.readText()
      assertEquals(1, run(manifest, output))
      assertEquals(original, output.readText())
      assertEquals(1, run(manifest, manifest))
    }

  @Test
  fun duplicateIdsAndLaterHashFailuresNeverPublishPartialPredictions() =
    withWorkspace { directory ->
      val audio = File(directory, "tone.wav")
      writeStereoWav(audio, 22_050, tone(22_050, 0.1))
      val manifest = File(directory, "requests.jsonl")
      val output = File(directory, "predictions.jsonl")
      val first = request("first", audio)
      manifest.writeText("$first\n$first\n")
      assertEquals(1, run(manifest, output))
      assertFalse(output.exists())
      val badHash = JsonObject(request("second", audio) + ("audio_sha256" to JsonPrimitive("0".repeat(64))))
      manifest.writeText("$first\n$badHash\n")
      assertEquals(1, run(manifest, output))
      assertFalse(output.exists())
      assertFalse(directory.listFiles().orEmpty().any { it.name.startsWith(".acoustic-evidence-") })
    }

  @Test
  fun rejectsInvalidRequestsAndRepositoryOutputs() =
    withWorkspace { directory ->
      val manifest = File(directory, "requests.jsonl")
      val output = File(directory, "predictions.jsonl")
      for (content in listOf("", "\n", "{}\n", "{\"id\":12}\n")) {
        manifest.writeText(content)
        assertEquals(1, run(manifest, output))
        assertFalse(output.exists())
      }
      val repository = File(directory, "checkout").apply { mkdir() }
      File(repository, ".git").writeText("gitdir: elsewhere")
      assertEquals(1, run(manifest, File(repository, "private.jsonl")))
      assertEquals(1, AcousticEvidenceCli.run(arrayOf("--requests", manifest.path)))
      assertEquals(1, AcousticEvidenceCli.run(arrayOf("--output", output.path, "--output", output.path)))
    }

  @Test
  fun truncatedWavKeepsExactValidCountWithoutCompactingBackingArray() =
    withWorkspace { directory ->
      val audio = File(directory, "truncated.wav")
      val declaredSampleCount = (22_050 * 0.1).roundToInt()
      writeStereoWav(audio, 22_050, tone(22_050, 0.1))
      val wavBytes = audio.readBytes()
      audio.writeBytes(wavBytes.copyOf(wavBytes.size - 16))

      val decoded = AcousticEvidenceCli.decodeWave(audio)

      assertEquals(declaredSampleCount - 4, decoded.sampleCount)
      assertTrue(decoded.samples.size > decoded.sampleCount)
      val frames = AcousticEvidenceCli.analyzeSamples(decoded.samples, decoded.sampleRate, decoded.sampleCount)
      assertTrue(frames.last().time_s < decoded.sampleCount.toDouble() / decoded.sampleRate)
    }

  @Test
  fun readsPublicDataset24BitWavWithoutChangingSourceClockOrPitch() =
    withWorkspace { directory ->
      val audio = File(directory, "public-24bit.wav")
      writeStereoWav(audio, 48_000, tone(48_000, 0.4, delayS = 0.1), bits = 24)
      val manifest = File(directory, "requests.jsonl")
      manifest.writeText(request("public", audio).toString() + "\n")
      val output = File(directory, "predictions.jsonl")
      assertEquals(0, run(manifest, output))
      val prediction = Json.parseToJsonElement(output.readText().trim()).jsonObject
      assertEquals(48_000, prediction.getValue("sample_rate").jsonPrimitive.int)
      assertEquals(0.4, prediction.getValue("duration_s").jsonPrimitive.double, 1.0 / 48_000)
      val stable =
        prediction.getValue("frames").jsonArray.filter { frame ->
          frame.jsonObject
            .getValue("time_s")
            .jsonPrimitive.double in 0.2..0.3
        }
      assertTrue(stable.isNotEmpty())
      stable.forEach { frame ->
        val hz =
          frame.jsonObject
            .getValue("hz")
            .jsonPrimitive.double
        assertTrue(abs(hz - 443.7) < 3)
      }
    }

  private fun run(
    manifest: File,
    output: File,
  ): Int = AcousticEvidenceCli.run(arrayOf("--requests", manifest.path, "--output", output.path))

  private fun request(
    id: String,
    audio: File,
  ): JsonObject =
    buildJsonObject {
      put("id", id)
      put("audio", audio.absolutePath)
      put("audio_sha256", hash(audio))
      put("dataset", "synthetic-test")
      put("reference", buildJsonObject { put("hz", 9999) })
    }

  private fun hash(file: File): String =
    MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }

  private fun tone(
    rate: Int,
    durationS: Double,
    delayS: Double = 0.0,
  ): FloatArray =
    FloatArray((rate * durationS).roundToInt()) { index ->
      if (index < rate * delayS) 0f else (0.5 * sin(2 * PI * 443.7 * index / rate)).toFloat()
    }

  private fun writeStereoWav(
    file: File,
    sampleRate: Int,
    samples: FloatArray,
    bits: Int = 16,
  ) {
    val frameSize = bits / 8 * 2
    val dataSize = samples.size * frameSize
    val buffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
    buffer.put("RIFF".toByteArray()).putInt(36 + dataSize).put("WAVEfmt ".toByteArray())
    buffer
      .putInt(16)
      .putShort(1.toShort())
      .putShort(2.toShort())
      .putInt(sampleRate)
    buffer.putInt(sampleRate * frameSize).putShort(frameSize.toShort()).putShort(bits.toShort())
    buffer.put("data".toByteArray()).putInt(dataSize)
    for (sample in samples) {
      if (bits == 24) {
        val pcm = (sample * 8388607).roundToInt()
        repeat(2) {
          buffer.put(pcm.toByte()).put((pcm shr 8).toByte()).put((pcm shr 16).toByte())
        }
      } else {
        val pcm = (sample * 32767).roundToInt().toShort()
        buffer.putShort(pcm).putShort(pcm)
      }
    }
    file.writeBytes(buffer.array())
  }

  private fun withWorkspace(block: (File) -> Unit) {
    val directory = Files.createTempDirectory("acoustic-evidence-cli-test-").toFile()
    try {
      block(directory)
    } finally {
      directory.deleteRecursively()
    }
  }
}
