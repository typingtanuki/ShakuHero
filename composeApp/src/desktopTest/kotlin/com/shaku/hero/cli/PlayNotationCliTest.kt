package com.shaku.hero.cli

import com.shaku.hero.audio.ShakuhachiSoundModelTonePlayerJvm
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.audio.TonePlayerJvm
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

class PlayNotationCliTest {
  @Test
  fun waitsForQueuedAudioLatencyBeforeReturning() =
    runBlocking {
      val start = TimeSource.Monotonic.markNow()

      awaitAudioOutput(30L)

      assertTrue(start.elapsedNow() >= 30.milliseconds)
    }

  @Test
  fun realisticOptionIsAcceptedByCliParser() {
    val capturedError = ByteArrayOutputStream()
    val originalError = System.err
    PrintStream(capturedError).use { errorStream ->
      try {
        System.setErr(errorStream)
        assertEquals(1, PlayNotationCli.run(arrayOf("--realistic")))
      } finally {
        System.setErr(originalError)
      }
    }

    assertTrue(capturedError.toString().contains("Missing notation file path."))
  }

  @Test
  fun helpDocumentsRealisticSoundModelMode() {
    val capturedOutput = ByteArrayOutputStream()
    val originalOutput = System.out
    PrintStream(capturedOutput).use { outputStream ->
      try {
        System.setOut(outputStream)
        assertEquals(0, PlayNotationCli.run(arrayOf("--help")))
      } finally {
        System.setOut(originalOutput)
      }
    }

    val help = capturedOutput.toString()
    assertTrue(help.contains("--realistic"))
    assertTrue(help.contains("shakuhachi sound model"))
  }

  @Test
  fun exitsNonzeroWhenAudioOutputCannotBePrepared() {
    val notationFile = File.createTempFile("tone-output-failure", ".txt")
    notationFile.writeText("ロ|0|")
    var releaseCount = 0
    val failingPlayer =
      object : TonePlayer {
        override suspend fun prepare(): Result<Unit> = Result.failure(IllegalStateException("Audio device unavailable"))

        override fun playTone(
          frequency: Float,
          durationMs: Long,
          volume: Float,
          attackStrength: Float,
          releaseStrength: Float,
          vibrato: Float,
          tremoloAmplitude: Float,
          pitchBend: Float,
          decay: Float,
          expression: Float,
          brightness: Float,
          aftertouch: Float,
          portamento: Boolean,
          repeatArticulation: Boolean,
          endVolume: Float,
        ) = Unit

        override fun stopTone() = Unit

        override fun release() {
          releaseCount++
        }
      }
    val capturedError = ByteArrayOutputStream()
    val originalError = System.err
    val exitCode =
      try {
        PrintStream(capturedError).use { errorStream ->
          System.setErr(errorStream)
          PlayNotationCli.run(arrayOf(notationFile.absolutePath), tonePlayerFactory = { failingPlayer })
        }
      } finally {
        System.setErr(originalError)
        notationFile.delete()
      }

    assertEquals(1, exitCode)
    assertEquals(1, releaseCount)
    assertTrue(capturedError.toString().contains("Audio device unavailable"))
  }

  @Test
  fun realisticModeSelectsSoundModelPlayer() {
    assertIs<ShakuhachiSoundModelTonePlayerJvm>(PlayNotationCli.createTonePlayer(realistic = true))
  }

  @Test
  fun defaultModeSelectsTonePlayer() {
    assertIs<TonePlayerJvm>(PlayNotationCli.createTonePlayer(realistic = false))
  }
}
