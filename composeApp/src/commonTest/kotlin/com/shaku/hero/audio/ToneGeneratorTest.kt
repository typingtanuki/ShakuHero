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
  fun repeatedShortNoteHasABriefSilenceAndResumesSound() {
    generator.targetFrequency = 440f
    generator.targetVolume = 1f
    generator.isNoteActive = true
    repeat(882) { generator.nextSample() }

    generator.triggerRepeatArticulation()
    repeat((sampleRate * 0.0025f).toInt()) { generator.nextSample() }
    repeat(20) { assertTrue(generator.nextSample() == 0.0) }
    var soundReturned = false
    repeat((sampleRate * 0.01f).toInt()) {
      if (generator.nextSample() != 0.0) soundReturned = true
    }
    assertTrue(soundReturned, "Repeat articulation should restore the same sustained tone")
  }

  @Test
  fun atariIsBriefAndUsesASmallPitchExcursion() {
    val atariGenerator = ToneGenerator(sampleRate)
    atariGenerator.targetFrequency = 440f
    atariGenerator.targetVolume = 1f
    atariGenerator.isNoteActive = true
    atariGenerator.triggerAtari()

    repeat((sampleRate * 0.0075f).toInt()) { atariGenerator.nextSample() }
    assertTrue(atariGenerator.currentAtariFrequencyFactor in 0.99f..1f)
    assertTrue(atariGenerator.currentAtariFrequencyFactor < 1f)

    repeat((sampleRate * 0.01f).toInt()) { atariGenerator.nextSample() }
    assertEquals(1f, atariGenerator.currentAtariFrequencyFactor)
  }
}
