package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ToneGeneratorTest {
  private val sampleRate = 44100f
  private val generator = ToneGenerator(sampleRate)

  @Test
  fun restartingAnAudibleNoteDoesNotStepItsGainOrModulationPhase() {
    for (offset in listOf(0, 17, 37, 73)) {
      val sustained = transitionVoice(0.7f)
      val restarted = transitionVoice(0.7f)
      repeat(72_000 + offset) {
        sustained.nextSample()
        restarted.nextSample()
      }
      restarted.isNoteActive = false
      restarted.isNoteActive = true
      val uninterruptedSample = sustained.nextSample()
      val restartedSample = restarted.nextSample()
      assertTrue(abs(restartedSample - uninterruptedSample) < 0.002, "Note restart must not introduce a gain step")
      var energy = 0.0
      repeat(3_000) {
        val sample = restarted.nextSample()
        energy += sample * sample
      }
      assertTrue(sqrt(energy / 3_000) > 0.05, "Restart must retain audible note energy")
    }
  }

  @Test
  fun changingNoteVolumeIsSmoothAndStillReachesTheRequestedLevel() {
    val reference = transitionVoice(0.2f)
    val louder = transitionVoice(0.2f)
    repeat(72_037) {
      reference.nextSample()
      louder.nextSample()
    }
    louder.setVolumeRamp(0.8f, 0.8f, 1_000L)
    assertTrue(abs(louder.nextSample() - reference.nextSample()) < 0.003, "Volume change must not click")
    repeat(2_400) {
      reference.nextSample()
      louder.nextSample()
    }
    var referenceEnergy = 0.0
    var louderEnergy = 0.0
    repeat(2_400) {
      val referenceSample = reference.nextSample()
      val louderSample = louder.nextSample()
      referenceEnergy += referenceSample * referenceSample
      louderEnergy += louderSample * louderSample
    }
    val amplitudeRatio = sqrt(louderEnergy / referenceEnergy)
    assertTrue(amplitudeRatio in 3.6..4.4, "Smoothing must preserve the requested fourfold gain change: $amplitudeRatio")
  }

  @Test
  fun releaseKeepsTheAttainedLevelForFadeAndCrescendo() =
    runBlocking {
      val levels = listOf(0.8f to 0f, 0.1f to 0.9f)
      for (level in levels) {
        val releaseGenerator = ToneGenerator(sampleRate)
        releaseGenerator.targetFrequency = 440f
        releaseGenerator.setVolumeRamp(level.first, level.second, 1_000L)
        releaseGenerator.attackStrength = 2f
        releaseGenerator.releaseStrength = 2f
        releaseGenerator.isNoteActive = true
        repeat((sampleRate * 0.9f).toInt()) { releaseGenerator.nextSample() }
        val beforeReleaseRms = windowRms(releaseGenerator, (sampleRate * 0.01f).toInt())
        delay(80L)

        releaseGenerator.isNoteActive = false
        val afterReleaseRms = windowRms(releaseGenerator, (sampleRate * 0.01f).toInt())

        if (level.second < level.first) {
          assertTrue(
            afterReleaseRms < beforeReleaseRms,
            "A fading tone must continue releasing from its attained level: $beforeReleaseRms -> $afterReleaseRms",
          )
        } else {
          assertTrue(
            afterReleaseRms > beforeReleaseRms * 0.6,
            "A crescendo must release from its attained level: $beforeReleaseRms -> $afterReleaseRms",
          )
        }
      }
    }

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

  private fun windowRms(
    generator: ToneGenerator,
    sampleCount: Int,
  ): Double {
    var sumSquares = 0.0
    repeat(sampleCount) {
      val sample = generator.nextSample()
      sumSquares += sample * sample
    }
    return sqrt(sumSquares / sampleCount)
  }

  private fun transitionVoice(volume: Float): ToneGenerator =
    ToneGenerator(48_000f).apply {
      targetFrequency = 440f
      setVolumeRamp(volume, volume, 4_000L)
      isNoteActive = true
    }
}
