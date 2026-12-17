package com.shaku.hero.cli

import com.shaku.hero.audio.ShakuhachiSoundModel
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.security.MessageDigest
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SyntheticPhraseCliTest {
  @Test
  fun batchExportsActualPrivateWavesAndRepeatableDryReferences() =
    withWorkspace { directory ->
      val requests = File(directory, "requests.jsonl")
      val output = File(directory, "rendered.jsonl")
      val firstRequests =
        listOf(
          request(directory, "guide", 22_050),
          request(directory, "harmonic", 48_000),
        )
      requests.writeText(firstRequests.joinToString("\n") { Json.encodeToString(it) } + "\n")
      assertEquals(0, run(requests, output))
      val first = output.readLines().map { Json.parseToJsonElement(it).jsonObject }
      assertEquals(2, first.size)
      for (index in first.indices) {
        val record = first[index]
        val request = firstRequests[index]
        val audio = File(record.getValue("audio").jsonPrimitive.content)
        val bytes = audio.readBytes()
        val header = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(bytes, 8, 4, Charsets.US_ASCII))
        assertEquals(request.sample_rate, header.getInt(24))
        assertEquals(1, header.getShort(22).toInt())
        assertEquals(16, header.getShort(34).toInt())
        assertEquals(44 + request.sample_rate * 2 / 2, bytes.size)
        assertEquals(bytes.size - 44, header.getInt(40))
        assertTrue(bytes.drop(44).any { it.toInt() != 0 })
        assertEquals(hash(bytes), record.getValue("audio_sha256").jsonPrimitive.content)
        assertEquals(PosixFilePermissions.fromString("rw-------"), Files.getPosixFilePermissions(audio.toPath()))
        assertEquals(0.5, record.getValue("duration_s").jsonPrimitive.double)
        assertEquals(50, record.getValue("frames").jsonArray.size)
        val repeatedRequest = request.copy(audio_output = File(directory, "repeat-${request.renderer}.wav").path)
        requests.writeText(Json.encodeToString(repeatedRequest) + "\n")
        val repeatedOutput = File(directory, "repeat-${request.renderer}.jsonl")
        assertEquals(0, run(requests, repeatedOutput))
        val repeated = Json.parseToJsonElement(repeatedOutput.readText().trim()).jsonObject
        assertContentEquals(bytes, File(repeatedRequest.audio_output).readBytes())
        assertEquals(record.getValue("frames"), repeated.getValue("frames"))
        assertEquals(record.getValue("events"), repeated.getValue("events"))
      }
      assertEquals(PosixFilePermissions.fromString("rw-------"), Files.getPosixFilePermissions(output.toPath()))
      val before = output.readBytes()
      assertEquals(1, run(requests, output))
      assertContentEquals(before, output.readBytes())
    }

  @Test
  fun guideModulationUsesSourceSamplesAndInternalFrequencyRatherThanNominalPitch() {
    val event =
      SyntheticPhraseCli.Event(
        onset_s = 0.023,
        offset_s = 0.173,
        hz = 440.0,
        bend_start_cents = -100.0,
        bend_end_cents = 200.0,
        vibrato_cents = 30.0,
        vibrato_rate_hz = 6.0,
      )
    for (rate in listOf(8_000, 22_050, 48_000)) {
      val rendered = SyntheticPhraseCli.render(SyntheticPhraseCli.Request("clock", "guide", rate, 0.4, listOf(event), "/unused.wav"))
      for (frame in rendered.frames) {
        if (frame.time_s >= 0.04 && frame.time_s < 0.17) {
          val sample = (frame.time_s * rate).roundToInt()
          val onset = kotlin.math.ceil(event.onset_s * rate).toInt()
          val offset = kotlin.math.ceil(event.offset_s * rate).toInt()
          val local = sample - onset
          val bend = -100.0 + 300.0 * local / (offset - onset)
          val vibrato = 30.0 * sin(2.0 * PI * 6.0 * local / rate)
          val expected = (440.0 * 2.0.pow((bend + vibrato) / 1200.0)).toFloat().toDouble()
          assertEquals(expected, assertNotNull(frame.hz), 0.001)
        }
      }
      assertTrue(rendered.frames.filter { it.time_s < 0.02 }.all { it.hz == null })
      assertTrue(rendered.frames.any { it.time_s > event.offset_s && it.hz != null })
      assertTrue(rendered.frames.filter { it.time_s > 0.33 }.all { it.hz == null })
    }
  }

  @Test
  fun harmonicReferencesFollowSmoothedOscillatorAndNaturalReleaseNotCommandOffset() {
    val rate = 8_000
    val event = SyntheticPhraseCli.Event(0.025, 0.15, 660.0, bend_end_cents = 600.0)
    val request = SyntheticPhraseCli.Request("harmonic", "harmonic", rate, 0.3, listOf(event), "/unused.wav")
    val rendered = SyntheticPhraseCli.render(request)
    val onset = (event.onset_s * rate).roundToInt()
    val offset = (event.offset_s * rate).roundToInt()

    fun commandedFrequency(sample: Int): Float {
      val elapsed = sample.coerceAtMost(offset - 1) - onset
      val bend = event.bend_end_cents * elapsed / (offset - onset)
      return (event.hz * 2.0.pow(bend / 1200.0)).toFloat()
    }

    val independent = ShakuhachiSoundModel(rate.toFloat())
    var frameIndex = 2
    for (sample in onset until rendered.samples.size) {
      independent.nextSample(commandedFrequency(sample), if (sample < offset) 1f else 0f, 0.5f)
      if (frameIndex < rendered.frames.size && sample == (rendered.frames[frameIndex].time_s * rate).roundToInt()) {
        val frame = rendered.frames[frameIndex]
        if (independent.renderedEnvelope > 0f) {
          assertEquals(independent.renderedFrequencyHz.toDouble(), frame.hz)
        } else {
          assertNull(frame.hz)
        }
        frameIndex++
      }
    }

    // The first sounding sample starts at the command pitch; later bend changes are smoothed.
    assertEquals(event.hz, rendered.frames[2].hz)
    val bendingFrame = rendered.frames[10]
    val bentHz = assertNotNull(bendingFrame.hz)
    assertTrue(bentHz > event.hz)
    assertTrue(bentHz < commandedFrequency((bendingFrame.time_s * rate).roundToInt()))

    // Release from full pressure lasts about 80 ms, so the 225 ms center is still voiced.
    assertNotNull(rendered.frames[15].hz)
    assertNotNull(rendered.frames[22].hz)
    assertNull(rendered.frames[23].hz)
    assertTrue((1_250..1_700).any { abs(rendered.samples[it]) > 0.01f })
    assertTrue((1_900 until rendered.samples.size).all { rendered.samples[it] == 0f })
  }

  @Test
  fun adjacentSamePitchCommandsRemainIndependentAttacksAndOverlappingFrequenciesAreNotInvented() {
    val first = SyntheticPhraseCli.Event(0.02, 0.15, 660.0)
    val second = SyntheticPhraseCli.Event(0.15, 0.27, 660.0)
    for (renderer in listOf("guide", "harmonic")) {
      val request = SyntheticPhraseCli.Request("reattack", renderer, 8_000, 0.5, listOf(first, second), "/unused.wav")
      val combined = SyntheticPhraseCli.render(request)
      val firstOnly = SyntheticPhraseCli.render(request.copy(events = listOf(first)))
      val secondOnly = SyntheticPhraseCli.render(request.copy(events = listOf(second)))
      for (index in combined.samples.indices) assertEquals(firstOnly.samples[index] + secondOnly.samples[index], combined.samples[index])
      assertTrue(secondOnly.samples[1201] != 0f)
      val attackPeak = secondOnly.samples.sliceArray(1_200..1_220).maxOf { abs(it) }
      val sustainPeak = secondOnly.samples.sliceArray(1_500..1_600).maxOf { abs(it) }
      assertTrue(attackPeak < sustainPeak)
      val continuous = SyntheticPhraseCli.render(request.copy(events = listOf(first.copy(offset_s = second.offset_s))))
      assertFalse(combined.samples.contentEquals(continuous.samples))
      val different = SyntheticPhraseCli.render(request.copy(events = listOf(first, second.copy(hz = 880.0))))
      assertFalse(different.frames.any { it.time_s == 0.165 })
      assertTrue(different.unknownReferenceCentersS.contains(0.165))
      assertNotNull(different.frames.single { it.time_s == 0.325 }.hz)
    }
  }

  @Test
  fun unequalDryOverlapIsExportedAsUnknownSparseReferenceNotKnownSilence() =
    withWorkspace { directory ->
      val requests = File(directory, "requests.jsonl")
      val output = File(directory, "output.jsonl")
      val base = request(directory, "guide", 8_000)
      val overlapping =
        base.copy(
          events =
            listOf(
              SyntheticPhraseCli.Event(0.02, 0.15, 660.0),
              SyntheticPhraseCli.Event(0.15, 0.27, 880.0),
            ),
        )
      requests.writeText(Json.encodeToString(overlapping) + "\n")
      assertEquals(0, run(requests, output))
      val record = Json.parseToJsonElement(output.readText().trim()).jsonObject
      val frames = record.getValue("frames").jsonArray
      val metadata = record.getValue("metadata").jsonObject
      val unknown = metadata.getValue("unknown_reference_centers_s").jsonArray
      assertTrue(unknown.any { it.jsonPrimitive.double == 0.165 })
      assertTrue(
        frames.none {
          it.jsonObject
            .getValue("time_s")
            .jsonPrimitive.double == 0.165
        },
      )
      assertEquals(unknown.size.toString(), metadata.getValue("unknown_reference_center_count").jsonPrimitive.content)
      val silentFrequency =
        frames
          .first()
          .jsonObject
          .getValue("hz")
      assertEquals("null", silentFrequency.toString())
      assertEquals(50, frames.size + unknown.size)
    }

  @Test
  fun guideRetainsAudibleReleaseAfterCommandThenBecomesSilentOnSampleClock() {
    val event = SyntheticPhraseCli.Event(0.0, 0.1, 440.0, volume = 0.5)
    val rendered = SyntheticPhraseCli.render(SyntheticPhraseCli.Request("release", "guide", 8_000, 0.3, listOf(event), "/unused.wav"))
    val earlyRelease = rendered.samples.sliceArray(880..1120)
    val lateRelease = rendered.samples.sliceArray(1760..1960)
    val earlyEnergy = earlyRelease.sumOf { it.toDouble() * it } / earlyRelease.size
    val lateEnergy = lateRelease.sumOf { it.toDouble() * it } / lateRelease.size
    assertTrue(earlyEnergy > 0.00001)
    assertTrue(lateEnergy < earlyEnergy * 0.4)
    assertNotNull(rendered.frames[20].hz)
    assertNull(rendered.frames[25].hz)
    assertTrue(rendered.samples.sliceArray(2_000..2_399).all { it == 0f })
  }

  @Test
  fun invalidLaterRecordsAndConflictingPathsNeverPublishPartialOutputs() =
    withWorkspace { directory ->
      val requests = File(directory, "requests.jsonl")
      val output = File(directory, "output.jsonl")
      val valid = request(directory, "guide", 8_000)
      val invalid = request(directory, "harmonic", 8_000).copy(events = listOf(SyntheticPhraseCli.Event(0.2, 0.1, 440.0)))
      requests.writeText(Json.encodeToString(valid) + "\n" + Json.encodeToString(invalid) + "\n")
      assertEquals(1, run(requests, output))
      assertFalse(File(valid.audio_output).exists())
      assertFalse(output.exists())
      requests.writeText(Json.encodeToString(valid) + "\n" + Json.encodeToString(valid.copy(id = "other")) + "\n")
      assertEquals(1, run(requests, output))
      val existing = File(valid.audio_output)
      existing.writeText("keep")
      requests.writeText(Json.encodeToString(valid) + "\n")
      assertEquals(1, run(requests, output))
      assertEquals("keep", existing.readText())
      val repo = File(directory, "repo").apply { mkdir() }
      File(repo, ".git").mkdir()
      requests.writeText(Json.encodeToString(valid.copy(audio_output = File(repo, "private.wav").path)) + "\n")
      assertEquals(1, run(requests, output))
      assertFalse(File(repo, "private.wav").exists())
      assertFalse(output.exists())
    }

  @Test
  fun emptySilentPhrasesAndFinalPartialFrameHaveExactSourceDuration() {
    val rendered = SyntheticPhraseCli.render(SyntheticPhraseCli.Request("silence", "guide", 8_000, 0.010375, emptyList(), "/unused.wav"))
    assertEquals(83, rendered.samples.size)
    assertEquals(2, rendered.frames.size)
    assertEquals(81.0 / 8_000, rendered.frames.last().time_s)
    assertTrue(rendered.frames.all { it.hz == null })
    assertTrue(rendered.samples.all { it == 0f })
  }

  @Test
  fun rejectsNonfiniteClocksAliasedModulationAndNonmonophonicCommands() =
    withWorkspace { directory ->
      val requests = File(directory, "requests.jsonl")
      val output = File(directory, "output.jsonl")
      val valid = request(directory, "guide", 8_000)
      val bad =
        listOf(
          valid.copy(sample_rate = 0),
          valid.copy(duration_s = 0.0),
          valid.copy(renderer = "fake"),
          valid.copy(events = listOf(SyntheticPhraseCli.Event(-0.1, 0.1, 440.0))),
          valid.copy(events = listOf(SyntheticPhraseCli.Event(0.0, 0.1, 1_000.0))),
          valid.copy(events = listOf(SyntheticPhraseCli.Event(0.0, 0.1, 880.0, vibrato_cents = 200.0))),
          valid.copy(events = listOf(SyntheticPhraseCli.Event(0.0, 0.1, 440.0, volume = 1.1))),
          valid.copy(events = listOf(SyntheticPhraseCli.Event(0.0, 0.2, 440.0), SyntheticPhraseCli.Event(0.1, 0.3, 440.0))),
        )
      for (record in bad) {
        requests.writeText(Json.encodeToString(record) + "\n")
        assertEquals(1, run(requests, output))
        assertFalse(output.exists())
      }
      requests.writeText(Json.encodeToString(valid).replace("0.5", "1e999") + "\n")
      assertEquals(1, run(requests, output))
      assertFalse(output.exists())
    }

  private fun request(
    directory: File,
    renderer: String,
    rate: Int,
  ): SyntheticPhraseCli.Request =
    SyntheticPhraseCli.Request(
      id = renderer,
      renderer = renderer,
      sample_rate = rate,
      duration_s = 0.5,
      events = listOf(SyntheticPhraseCli.Event(0.02, 0.2, 660.0)),
      audio_output = File(directory, "$renderer.wav").path,
    )

  private fun run(
    requests: File,
    output: File,
  ): Int = SyntheticPhraseCli.run(arrayOf("--requests", requests.path, "--output", output.path))

  private fun hash(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

  private fun withWorkspace(block: (File) -> Unit) {
    val directory = Files.createTempDirectory("synthetic-phrase-test-").toFile()
    try {
      block(directory)
    } finally {
      directory.deleteRecursively()
    }
  }
}
