package com.shaku.hero.audio

import com.shaku.hero.data.NoteFrequency
import com.shaku.hero.data.NoteFrequencyConverter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class NoteDetectorRangeTest {
  private val sampleRate = 44100
  private val durationSeconds = 0.1f
  private val notesC7toC4 =
    (
      NoteFrequencyConverter.getAllNotes(4, 6) +
        NoteFrequency("C7", NoteFrequencyConverter.noteToFrequency("C7"))
    ).reversed()
  private val nearbySemitoneOffsets = listOf(-2, 2)

  @Test
  fun testYinDetectsPureSineAcrossC4toC3() {
    val detector = YinPitchDetector()

    notesC7toC4.forEach { note ->
      detector.reset()
      val samples = generateSignal(note.frequency, harmonicAmplitude = 0.0f, noiseAmplitude = 0.0f, seed = 0)
      val result = detector.detectPitch(samples, sampleRate)

      assertNotNull(result.pitch, "YIN should detect pitch for ${note.name}")
      val difference = abs(result.pitch - note.frequency)
      assertTrue(
        difference <= note.frequency * 0.02f,
        "YIN pitch for ${note.name} should be within 2%, got ${result.pitch}",
      )
      assertTrue(
        result.confidence >= 0.5f,
        "YIN confidence for ${note.name} should be reasonable, got ${result.confidence}",
      )
    }
  }

  @Test
  fun testYinDetectsSineWithHarmonicAcrossC4toC3() {
    val detector = YinPitchDetector()

    notesC7toC4.forEachIndexed { index, note ->
      detector.reset()
      val samples =
        generateSignal(
          note.frequency,
          harmonicAmplitude = 0.2f,
          noiseAmplitude = 0.0f,
          seed = index,
        )
      val result = detector.detectPitch(samples, sampleRate)

      assertNotNull(result.pitch, "YIN should detect pitch for ${note.name} with harmonic")
      val difference = abs(result.pitch - note.frequency)
      assertTrue(
        difference <= note.frequency * 0.03f,
        "YIN pitch for ${note.name} with harmonic should be within 3%, got ${result.pitch}",
      )
      assertTrue(
        result.confidence >= 0.4f,
        "YIN confidence for ${note.name} with harmonic should be reasonable, got ${result.confidence}",
      )
    }
  }

  @Test
  fun testYinDetectsSineWithHarmonicAndNoiseAcrossC4toC3() {
    val detector = YinPitchDetector()

    notesC7toC4.forEachIndexed { index, note ->
      detector.reset()
      val samples =
        generateSignal(
          note.frequency,
          harmonicAmplitude = 0.2f,
          noiseAmplitude = 0.05f,
          seed = index + 100,
        )
      val result = detector.detectPitch(samples, sampleRate)

      assertNotNull(result.pitch, "YIN should detect pitch for ${note.name} with harmonic + noise")
      val difference = abs(result.pitch - note.frequency)
      assertTrue(
        difference <= note.frequency * 0.05f,
        "YIN pitch for ${note.name} with harmonic + noise should be within 5%, got ${result.pitch}",
      )
    }
  }

  @Test
  fun defaultGoertzelWindowDetectsAShortHarmonicRichNote() {
    val frequency = 293.66f
    val samples = generateSignal(frequency, harmonicAmplitude = 0.25f, noiseAmplitude = 0.02f, seed = 42, duration = 0.05f)
    val detector = GoertzelNoteDetector(useYinGuard = true)

    val result = detector.detectExpectedNote(samples, sampleRate, frequency, precision = 0.8f)

    assertTrue(result.isExpected, "A 50ms shakuhachi-like note should fit the default analysis window")
  }

  @Test
  fun yinGuardHandlesNarrowAcceptedFrequencyRanges() {
    val expectedFrequency = 293.66f
    val tolerance = 10.0 / 1200.0
    val minimumFrequency = expectedFrequency * 2.0.pow(-tolerance).toFloat()
    val maximumFrequency = expectedFrequency * 2.0.pow(tolerance).toFloat()
    val range = minimumFrequency..maximumFrequency
    val samples = generateSignal(expectedFrequency, harmonicAmplitude = 0.25f, noiseAmplitude = 0.01f, seed = 31)
    val detector = GoertzelNoteDetector(useYinGuard = true)

    val result = detector.detectExpectedNote(samples, sampleRate, expectedFrequency, 0.8f, range)

    assertTrue(result.isExpected)
  }

  @Test
  fun broadbandNoiseDoesNotPassHarmonicConcentrationGate() {
    val random = Random(91)
    val noise = FloatArray(sampleRate / 10) { (random.nextFloat() * 2f - 1f) * 0.3f }
    val detector = GoertzelNoteDetector()

    val result = detector.detectExpectedNote(noise, sampleRate, 293.66f, precision = 0.5f)

    assertFalse(result.isExpected, "Broadband noise should not match an expected note")
  }

  @Test
  fun expectedNoteDetectorAcceptsConsecutivePitchChangesWithoutReusingThePreviousWindow() {
    val detector = GoertzelNoteDetector(useYinGuard = true)
    val firstFrequency = 293.66f
    val nextFrequency = 349.23f
    val firstSamples = generateSignal(firstFrequency, harmonicAmplitude = 0.2f, noiseAmplitude = 0.01f, seed = 1)
    val partialNextSamples =
      generateSignal(nextFrequency, harmonicAmplitude = 0.2f, noiseAmplitude = 0.01f, seed = 2, duration = 0.002f)
    val nextSamples = generateSignal(nextFrequency, harmonicAmplitude = 0.2f, noiseAmplitude = 0.01f, seed = 3)

    assertTrue(detector.detectExpectedNote(firstSamples, sampleRate, firstFrequency, 0.8f).isExpected)
    detector.reset()
    assertFalse(detector.detectExpectedNote(partialNextSamples, sampleRate, nextFrequency, 0.8f).isExpected)
    assertTrue(detector.detectExpectedNote(nextSamples, sampleRate, nextFrequency, 0.8f).isExpected)
  }

  @Test
  fun testGoertzelDetectsPureSineAcrossC4toC3At100ms() {
    val detector = GoertzelNoteDetector(windowMs = 100, hopMs = 20)

    notesC7toC4.forEach { note ->
      detector.reset()
      val samples = generateSignal(note.frequency, harmonicAmplitude = 0.0f, noiseAmplitude = 0.0f, seed = 0)
      val result = detector.detectExpectedNote(samples, sampleRate, note.frequency, precision = 0.8f)

      assertTrue(result.isExpected, "Goertzel should detect ${note.name} at 100ms window")
      assertNotNull(result.detectedFrequency, "Goertzel should report detected frequency for ${note.name}")
      assertTrue(
        result.proximity >= 0.6f,
        "Goertzel proximity for ${note.name} should be high, got ${result.proximity}",
      )
      nearbySemitoneOffsets.forEach { offset ->
        val shiftedFrequency = frequencyForSemitoneOffset(note.frequency, offset)
        detector.reset()
        val offsetResult =
          detector.detectExpectedNote(samples, sampleRate, shiftedFrequency, precision = 0.8f)

        assertFalse(
          offsetResult.isExpected,
          "Goertzel should not match ${note.name} at $offset semitone(s) with 100ms window",
        )
      }
    }
  }

  @Test
  fun testGoertzelDetectsSineWithHarmonicAcrossC4toC3At100ms() {
    val detector = GoertzelNoteDetector(windowMs = 100, hopMs = 20)

    notesC7toC4.forEachIndexed { index, note ->
      detector.reset()
      val samples =
        generateSignal(
          note.frequency,
          harmonicAmplitude = 0.1f,
          noiseAmplitude = 0.0f,
          seed = index,
        )
      val result = detector.detectExpectedNote(samples, sampleRate, note.frequency, precision = 0.8f)

      assertTrue(
        result.isExpected,
        "Goertzel should detect ${note.name} with harmonic at 100ms window",
      )
      assertTrue(
        result.proximity >= 0.5f,
        "Goertzel proximity for ${note.name} with harmonic should be high, got ${result.proximity}",
      )
      nearbySemitoneOffsets.forEach { offset ->
        val shiftedFrequency = frequencyForSemitoneOffset(note.frequency, offset)
        detector.reset()
        val offsetResult =
          detector.detectExpectedNote(samples, sampleRate, shiftedFrequency, precision = 0.8f)

        assertFalse(
          offsetResult.isExpected,
          "Goertzel should not match ${note.name} at $offset semitone(s) with harmonic at 100ms window",
        )
      }
    }
  }

  @Test
  fun testGoertzelDetectsSineWithHarmonicAndNoiseAcrossC4toC3At100ms() {
    val detector = GoertzelNoteDetector(windowMs = 100, hopMs = 20)

    notesC7toC4.forEachIndexed { index, note ->
      detector.reset()
      val samples =
        generateSignal(
          note.frequency,
          harmonicAmplitude = 0.2f,
          noiseAmplitude = 0.05f,
          seed = index + 200,
        )
      val result = detector.detectExpectedNote(samples, sampleRate, note.frequency, precision = 0.8f)

      assertTrue(
        result.isExpected,
        "Goertzel should detect ${note.name} with harmonic + noise at 100ms window",
      )
      assertTrue(
        result.proximity >= 0.5f,
        "Goertzel proximity for ${note.name} with harmonic + noise should be acceptable, got ${result.proximity}",
      )
      nearbySemitoneOffsets.forEach { offset ->
        val shiftedFrequency = frequencyForSemitoneOffset(note.frequency, offset)
        detector.reset()
        val offsetResult =
          detector.detectExpectedNote(samples, sampleRate, shiftedFrequency, precision = 0.8f)

        assertFalse(
          offsetResult.isExpected,
          "Goertzel should not match ${note.name} at $offset semitone(s) with harmonic + noise at 100ms window",
        )
      }
    }
  }

  @Test
  fun testGoertzelRejectsLowVolumeSignals() {
    val detector = GoertzelNoteDetector(windowMs = 100, hopMs = 20)

    // Test with very low amplitude signals (below threshold)
    notesC7toC4.forEach { note ->
      detector.reset()
      // Generate signal with amplitude 0.001 (below 0.005 threshold)
      val samples = generateLowVolumeSignal(note.frequency, amplitude = 0.001f)
      val result = detector.detectExpectedNote(samples, sampleRate, note.frequency, precision = 0.8f)

      assertFalse(
        result.isExpected,
        "Goertzel should not detect ${note.name} with very low volume (0.001 amplitude)",
      )
      assertTrue(
        result.confidence < 0.1f,
        "Goertzel confidence should be very low for low volume signals, got ${result.confidence}",
      )
    }
  }

  @Test
  fun testGoertzelAcceptsAdequateVolumeSignals() {
    val detector = GoertzelNoteDetector(windowMs = 100, hopMs = 20)

    // Test with adequate amplitude signals (above threshold)
    notesC7toC4.forEach { note ->
      detector.reset()
      // Generate signal with amplitude 0.01 (above 0.005 threshold)
      val samples = generateLowVolumeSignal(note.frequency, amplitude = 0.01f)
      val result = detector.detectExpectedNote(samples, sampleRate, note.frequency, precision = 0.8f)

      assertTrue(
        result.isExpected,
        "Goertzel should detect ${note.name} with adequate volume (0.01 amplitude)",
      )
      assertTrue(
        result.confidence >= 0.3f,
        "Goertzel confidence should be reasonable for adequate volume, got ${result.confidence}",
      )
    }
  }

  @Test
  fun testGoertzelVolumeThresholdBoundary() {
    val detector = GoertzelNoteDetector(windowMs = 100, hopMs = 20)

    // Test signals around the threshold (0.005)
    val testNote = notesC7toC4.first() // Use first note for boundary testing

    // Just below threshold
    detector.reset()
    val lowSamples = generateLowVolumeSignal(testNote.frequency, amplitude = 0.004f)
    val lowResult = detector.detectExpectedNote(lowSamples, sampleRate, testNote.frequency, precision = 0.8f)
    assertFalse(lowResult.isExpected, "Should reject signal just below threshold (0.004)")

    // At threshold
    detector.reset()
    val thresholdSamples = generateLowVolumeSignal(testNote.frequency, amplitude = 0.005f)
    val thresholdResult = detector.detectExpectedNote(thresholdSamples, sampleRate, testNote.frequency, precision = 0.8f)
    // At threshold, behavior may vary, but shouldn't be strongly confident
    assertTrue(thresholdResult.confidence < 0.5f, "Should have low confidence at exact threshold")

    // Just above threshold - need higher amplitude to be reliably detected
    detector.reset()
    val highSamples = generateLowVolumeSignal(testNote.frequency, amplitude = 0.01f)
    val highResult = detector.detectExpectedNote(highSamples, sampleRate, testNote.frequency, precision = 0.8f)
    assertTrue(highResult.isExpected, "Should accept signal above threshold (0.01)")
  }

  private fun frequencyForSemitoneOffset(
    baseFrequency: Float,
    semitoneOffset: Int,
  ): Float = (baseFrequency * 2.0.pow(semitoneOffset / 12.0)).toFloat()

  private fun generateSignal(
    frequency: Float,
    harmonicAmplitude: Float,
    noiseAmplitude: Float,
    seed: Int,
    duration: Float = durationSeconds,
  ): FloatArray {
    val numSamples = (sampleRate * duration).toInt()
    val samples = FloatArray(numSamples)
    val random = Random(seed)

    for (i in 0 until numSamples) {
      val time = i.toFloat() / sampleRate.toFloat()
      var value = (sin(2.0 * PI * frequency * time) * 0.6).toFloat()

      if (harmonicAmplitude > 0f) {
        value += (sin(2.0 * PI * frequency * 2.0 * time) * harmonicAmplitude).toFloat()
      }

      if (noiseAmplitude > 0f) {
        val noise = (random.nextFloat() * 2.0f - 1.0f) * noiseAmplitude
        value += noise
      }

      samples[i] = value
    }

    return samples
  }

  private fun generateLowVolumeSignal(
    frequency: Float,
    amplitude: Float,
  ): FloatArray {
    val numSamples = (sampleRate * durationSeconds).toInt()
    val samples = FloatArray(numSamples)

    for (i in 0 until numSamples) {
      val time = i.toFloat() / sampleRate.toFloat()
      val value = (sin(2.0 * PI * frequency * time) * amplitude).toFloat()
      samples[i] = value
    }

    return samples
  }
}
