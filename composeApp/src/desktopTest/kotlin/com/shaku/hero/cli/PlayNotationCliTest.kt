package com.shaku.hero.cli

import java.io.ByteArrayOutputStream
import java.io.PrintStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlayNotationCliTest {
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
}
