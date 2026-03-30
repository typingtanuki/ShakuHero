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

  private fun frequencyForSemitoneOffset(
    baseFrequency: Float,
    semitoneOffset: Int,
  ): Float = (baseFrequency * 2.0.pow(semitoneOffset / 12.0)).toFloat()

  private fun generateSignal(
    frequency: Float,
    harmonicAmplitude: Float,
    noiseAmplitude: Float,
    seed: Int,
  ): FloatArray {
    val numSamples = (sampleRate * durationSeconds).toInt()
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
}
