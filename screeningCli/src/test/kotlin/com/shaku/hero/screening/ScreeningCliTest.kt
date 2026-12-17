package com.shaku.hero.screening

import com.shaku.hero.data.AudioChannelSelection
import com.shaku.hero.data.AudioFileReader
import com.shaku.hero.data.AudioStreamInfo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ScreeningCliTest {
  @Test
  fun outcomeFilterDoesNotOmitInputsAndRerunUpdatesOnlyMatchingPathAndHash() {
    val directory = Files.createTempDirectory("screening-cli-test")
    val firstInput = directory.resolve("first.wav")
    val secondInput = directory.resolve("second.wav")
    val manifest = directory.resolve("screening.json")
    val originalBytes = "fixture bytes are preserved".toByteArray()
    Files.write(firstInput, originalBytes)
    Files.write(secondInput, originalBytes)
    val reader = FixedAudioFileReader(tone(440.0))
    val firstOutput = StringBuilder()
    val firstError = StringBuilder()

    try {
      val firstExitCode =
        ScreeningCli.run(
          listOf("--manifest", manifest.toString(), "--outcome", "mixed", firstInput.toString()),
          reader,
          { FixedEventClassifier(windScores) },
          firstOutput,
          firstError,
        )

      assertEquals(0, firstExitCode)
      assertTrue(firstOutput.contains("displayed 0 result(s)"))
      assertTrue(firstOutput.contains("every input remains in the manifest"))
      assertFalse(firstOutput.contains("solo-likely\t"))
      assertTrue(firstError.isEmpty())
      assertTrue(originalBytes.contentEquals(Files.readAllBytes(firstInput)))
      val firstEntry = readEntries(manifest).single()
      assertEquals("screened", firstEntry["status"]?.jsonPrimitive?.content)
      assertEquals("solo-likely", firstEntry["decision"]?.jsonPrimitive?.content)
      assertEquals(firstInput.toAbsolutePath().normalize().toString(), firstEntry["path"]?.jsonPrimitive?.content)
      assertTrue(firstEntry["contentHash"]?.jsonPrimitive?.content?.matches(Regex("[0-9a-f]{64}")) == true)
      assertEquals(1, firstEntry["windows"]?.jsonArray?.size)
      assertNotNull(firstEntry["meanActiveEventScores"])

      val secondOutput = StringBuilder()
      val secondExitCode =
        ScreeningCli.run(
          listOf("--manifest", manifest.toString(), "--outcome", "uncertain", firstInput.toString(), secondInput.toString()),
          reader,
          { FixedEventClassifier(silentScores) },
          secondOutput,
          StringBuilder(),
        )

      assertEquals(0, secondExitCode)
      assertTrue(secondOutput.contains("displayed 2 result(s)"))
      val updatedEntries = readEntries(manifest)
      assertEquals(2, updatedEntries.size)
      assertTrue(updatedEntries.all { it["decision"]?.jsonPrimitive?.content == "uncertain" })
      assertEquals(1, updatedEntries.map { it["contentHash"]?.jsonPrimitive?.content }.distinct().size)
      assertEquals(2, updatedEntries.map { it["path"]?.jsonPrimitive?.content }.distinct().size)
      assertTrue(originalBytes.contentEquals(Files.readAllBytes(firstInput)))
      assertTrue(originalBytes.contentEquals(Files.readAllBytes(secondInput)))
    } finally {
      Files.deleteIfExists(manifest)
      Files.deleteIfExists(firstInput)
      Files.deleteIfExists(secondInput)
      Files.deleteIfExists(directory)
    }
  }

  @Test
  fun decodingFailureIsReportedAndRecordedInsteadOfDroppingInput() {
    val directory = Files.createTempDirectory("screening-cli-error-test")
    val input = directory.resolve("broken.mp3")
    val manifest = directory.resolve("screening.json")
    Files.writeString(input, "not an MP3")
    val output = StringBuilder()
    val errors = StringBuilder()

    try {
      val exitCode =
        ScreeningCli.run(
          listOf("--manifest", manifest.toString(), "--outcome", "solo-likely", input.toString()),
          FixedAudioFileReader(FloatArray(0), IllegalArgumentException("bad audio")),
          { FixedEventClassifier(windScores) },
          output,
          errors,
        )

      assertEquals(1, exitCode)
      assertTrue(errors.contains("bad audio"))
      assertEquals("error", readEntries(manifest).single()["status"]?.jsonPrimitive?.content)
      assertTrue(Files.exists(input))
    } finally {
      Files.deleteIfExists(manifest)
      Files.deleteIfExists(input)
      Files.deleteIfExists(directory)
    }
  }

  private fun readEntries(path: Path): List<JsonObject> {
    val root = Json.parseToJsonElement(Files.readString(path))
    val entries = root.jsonObject["entries"] ?: error("Manifest has no entries array.")
    return entries.jsonArray.map { entry -> entry.jsonObject }
  }

  private fun tone(frequencyHz: Double): FloatArray =
    FloatArray(15_360) { index ->
      (0.3 * sin(2.0 * PI * frequencyHz * index / 16_000.0)).toFloat()
    }

  private class FixedAudioFileReader(
    private val samples: FloatArray,
    private val failure: Exception? = null,
  ) : AudioFileReader {
    override fun streamAudioFile(
      path: String,
      onInfo: (AudioStreamInfo) -> Unit,
      onSamples: (FloatArray) -> Unit,
      channelSelection: AudioChannelSelection,
    ) {
      failure?.let { throw it }
      onInfo(AudioStreamInfo(sampleRate = 16_000, channels = 1, durationMs = 960L))
      onSamples(samples)
    }
  }

  private data class FixedEventClassifier(
    private val scores: AudioEventScores,
  ) : AudioEventClassifier {
    override val modelVersion = "test-model"

    override fun classifyWindow(samples: FloatArray): AudioEventScores = scores
  }

  private companion object {
    val windScores = AudioEventScores(0.8f, 0.7f, 0f, 0f, 0f, 0f, 0.8f)
    val silentScores = AudioEventScores(0f, 0f, 0f, 0f, 0f, 0f, 0f)
  }
}
