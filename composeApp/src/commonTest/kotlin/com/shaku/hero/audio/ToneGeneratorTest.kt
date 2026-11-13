package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.roundToInt
import kotlin.math.sqrt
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
  fun vibratoAtFullDepthStaysWithinTwentyCents() {
    val vibratoGenerator = ToneGenerator(sampleRate)
    vibratoGenerator.targetFrequency = 440f
    vibratoGenerator.targetVolume = 1f
    vibratoGenerator.vibratoDepth = 1f
    vibratoGenerator.isNoteActive = true
    val risingZeroCrossings = mutableListOf<Int>()
    var previousSample = 0.0

    repeat(sampleRate.toInt()) { sampleIndex ->
      val sample = vibratoGenerator.nextSample()
      if (sampleIndex > sampleRate.toInt() / 5 && previousSample <= 0.0 && sample > 0.0) {
        risingZeroCrossings.add(sampleIndex)
      }
      previousSample = sample
    }

    assertTrue(risingZeroCrossings.size > 10)
    for (index in 2 until risingZeroCrossings.size) {
      val averageCycleSamples = (risingZeroCrossings[index] - risingZeroCrossings[index - 2]) / 2f
      val frequency = sampleRate / averageCycleSamples
      assertTrue(frequency in 434f..446f, "Full-depth vibrato exceeded 20 cents: $frequency Hz")
    }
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

  @Test
  fun repeatArticulationTriggersTheAtariPitchExcursion() {
    val atariGenerator = ToneGenerator(sampleRate)
    atariGenerator.targetFrequency = 440f
    atariGenerator.isNoteActive = true

    atariGenerator.triggerRepeatArticulation()
    repeat((sampleRate * 0.0075f).toInt()) { atariGenerator.nextSample() }
    assertTrue(atariGenerator.currentAtariFrequencyFactor < 1f)

    repeat((sampleRate * 0.01f).toInt()) { atariGenerator.nextSample() }
    assertEquals(1f, atariGenerator.currentAtariFrequencyFactor)
  }

  @Test
  fun rendererSeparatesRepeatedNotesWithAnAtariAmplitudeDip() {
    val rendererSampleRate = 22_050
    val bpm = 80
    val note = ShakuhachiNoteWithRegister(ShakuhachiNote.RO, ShakuhachiRegister.OTSU, 4)
    val repeatedSamples =
      ToneGeneratorTestRenderer.renderNotes(
        listOf(note, note),
        ShakuhachiLength.L_1_8,
        bpm,
        rendererSampleRate,
      )
    val sustainedSamples =
      ToneGeneratorTestRenderer.renderNotes(
        listOf(note.copy(noteDuration = 8)),
        ShakuhachiLength.L_1_8,
        bpm,
        rendererSampleRate,
      )
    val noteBoundarySample = (note.noteDuration * 15_000.0 / bpm * rendererSampleRate / 1_000.0).roundToInt()
    val windowStart = noteBoundarySample + rendererSampleRate * 2 / 1_000
    val windowEnd = noteBoundarySample + rendererSampleRate * 6 / 1_000

    fun windowRms(samples: FloatArray): Double {
      var sumSquares = 0.0
      for (sampleIndex in windowStart until windowEnd) {
        val sample = samples[sampleIndex].toDouble()
        sumSquares += sample * sample
      }
      return sqrt(sumSquares / (windowEnd - windowStart))
    }

    assertTrue(windowRms(repeatedSamples) < windowRms(sustainedSamples) * 0.7)
  }
}
