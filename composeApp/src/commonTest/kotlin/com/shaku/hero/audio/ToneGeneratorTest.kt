package com.shaku.hero.audio

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ToneGeneratorTest {
  private val sampleRate = 44100f
  private val generator = ToneGenerator(sampleRate)

  @Test
  fun testShortNoteProducesSound() {
    generator.targetFrequency = 440f
    generator.targetVolume = 1.0f
    generator.isNoteActive = true

    // Generate some samples
    var producedSound = false
    for (i in 0 until 1000) {
      if (generator.nextSample() != 0.0) {
        producedSound = true
        break
      }
    }
    assertTrue(producedSound, "Generator should produce sound for an active note")
  }

  @Test
  fun testAtariUsesReducedSmoothPitchTransition() {
    val generator = ToneGenerator(sampleRate)
    val reference = ToneGenerator(sampleRate)
    for (tone in listOf(generator, reference)) {
      tone.targetFrequency = 440f
      tone.targetVolume = 1.0f
      tone.isNoteActive = true
      repeat(2000) { tone.nextSample() }
    }

    generator.triggerAtari(880f)
    assertEquals(reference.nextSample(), generator.nextSample())
    assertTrue(findCurrentPitchFactor(generator) == 1f)

    repeat((sampleRate * 0.005f).toInt()) { generator.nextSample() }
    val peakPitchFactor = findCurrentPitchFactor(generator)
    assertTrue(peakPitchFactor in 1.2f..1.31f, "Atari excursion should be reduced: $peakPitchFactor")

    repeat((sampleRate * 0.03f).toInt()) { generator.nextSample() }
    assertTrue(findCurrentPitchFactor(generator) == 1f, "Atari should return to the note pitch")
  }

  @Test
  fun testRepeatedShortNotes() {
    // Simulate two 16th notes at high BPM (e.g. 20ms each)
    generator.targetFrequency = 440f
    generator.targetVolume = 1.0f

    // Note 1
    generator.isNoteActive = true
    repeat(882) { generator.nextSample() } // ~20ms

    // Between notes
    generator.isNoteActive = false
    repeat(10) { generator.nextSample() }

    // Note 2 with Atari
    generator.triggerAtari(466.16f) // Bb vs A
    generator.isNoteActive = true

    var atariDetected = false
    repeat(250) {
      if (findCurrentPitchFactor(generator) > 1.01f) atariDetected = true
      generator.nextSample()
    }
    assertTrue(atariDetected, "Atari should be detected in repeated short notes")
  }

  private fun findCurrentPitchFactor(gen: ToneGenerator): Float {
    // Internal property access works in the same package within commonTest for commonMain
    return gen.currentFreqFactor
  }
}
