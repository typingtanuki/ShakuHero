package com.shaku.hero.cli

import com.shaku.hero.audio.ShakuhachiSoundModelTonePlayerJvm
import com.shaku.hero.audio.TonePlayerJvm
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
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
  fun realisticModeSelectsSoundModelPlayer() {
    assertIs<ShakuhachiSoundModelTonePlayerJvm>(PlayNotationCli.createTonePlayer(realistic = true))
  }

  @Test
  fun defaultModeSelectsTonePlayer() {
    assertIs<TonePlayerJvm>(PlayNotationCli.createTonePlayer(realistic = false))
  }
}
