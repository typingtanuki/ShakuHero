package com.shaku.hero.cli

import com.shaku.hero.data.WavFileParser
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AudioCleaningCliTest {
  @Test
  fun writesCleanedMonoWaveWithoutChangingInputOrSampleTimeline() {
    val input = File.createTempFile("clean-audio-source-", ".wav")
    val output = File(input.parentFile, "${input.nameWithoutExtension}-cleaned.wav")
    try {
      val sampleRate = 44_100
      val sourceSamples =
        FloatArray(sampleRate * 2) { sampleIndex ->
          val timeSeconds = sampleIndex.toDouble() / sampleRate
          val quietEdgeNote =
            if ((timeSeconds >= 0.1 && timeSeconds < 0.3) || (timeSeconds >= 1.7 && timeSeconds < 1.9)) {
              0.001 * sin(2.0 * PI * 440.0 * timeSeconds)
            } else {
              0.0
            }
          val note =
            if ((timeSeconds >= 0.5 && timeSeconds < 0.9) || (timeSeconds >= 1.2 && timeSeconds < 1.6)) {
              0.05 * sin(2.0 * PI * 440.0 * timeSeconds)
            } else {
              0.0
            }
          val noise =
            0.0008 * sin(2.0 * PI * 50.0 * timeSeconds) +
              0.0008 * sin(2.0 * PI * 12_000.0 * timeSeconds)
          (quietEdgeNote + note + noise).toFloat()
        }
      writeWave(input, sourceSamples, sampleRate)
      val originalInput = input.readBytes()

      assertEquals(0, AudioCleaningCli.run(arrayOf(input.path, output.path)))

      assertContentEquals(originalInput, input.readBytes())
      assertTrue(output.isFile)
      val cleaned = WavFileParser.parse(output.readBytes())
      assertEquals(sampleRate, cleaned.sampleRate)
      assertEquals(sourceSamples.size, cleaned.samples.size)
      assertEquals(0f, cleaned.samples.first())
      assertEquals(0f, cleaned.samples.last())
      val peak = cleaned.samples.maxOf { sample -> abs(sample) }
      assertTrue(peak in 0.75f..0.83f)
      val leadingQuietRms = rms(cleaned.samples, 6_615, 11_025)
      val trailingQuietRms = rms(cleaned.samples, 75_000, 79_410)
      assertTrue(leadingQuietRms > rms(sourceSamples, 6_615, 11_025) * 4.0)
      assertTrue(trailingQuietRms > rms(sourceSamples, 75_000, 79_410) * 4.0)
    } finally {
      input.delete()
      output.delete()
    }
  }

  @Test
  fun stereoChannelSelectionAvoidsAntiphaseCancellation() {
    val input = File.createTempFile("clean-audio-stereo-source-", ".wav")
    val mixedOutput = File(input.parentFile, "${input.nameWithoutExtension}-mix.wav")
    val leftOutput = File(input.parentFile, "${input.nameWithoutExtension}-left.wav")
    val rightOutput = File(input.parentFile, "${input.nameWithoutExtension}-right.wav")
    val sampleRate = 8_000
    val leftSamples =
      FloatArray(sampleRate) { sampleIndex ->
        (0.05 * sin(2.0 * PI * 440.0 * sampleIndex / sampleRate)).toFloat()
      }
    val rightSamples = FloatArray(sampleRate) { sampleIndex -> -leftSamples[sampleIndex] }
    try {
      writeStereoWave(input, leftSamples, rightSamples, sampleRate)
      val originalInput = input.readBytes()

      assertEquals(0, AudioCleaningCli.run(arrayOf(input.path, mixedOutput.path)))
      assertEquals(0, AudioCleaningCli.run(arrayOf(input.path, leftOutput.path, "--audio-channel", "left")))
      assertEquals(0, AudioCleaningCli.run(arrayOf(input.path, rightOutput.path, "--audio-channel", "right")))

      val mixed = WavFileParser.parse(mixedOutput.readBytes())
      val left = WavFileParser.parse(leftOutput.readBytes())
      val right = WavFileParser.parse(rightOutput.readBytes())
      assertTrue(mixed.samples.all { sample -> sample == 0f })
      assertTrue(left.samples.maxOf { sample -> abs(sample) } > 0.5f)
      assertTrue(right.samples.maxOf { sample -> abs(sample) } > 0.5f)
      assertEquals(sampleRate, left.sampleRate)
      assertEquals(leftSamples.size, left.samples.size)
      assertContentEquals(originalInput, input.readBytes())
    } finally {
      input.delete()
      mixedOutput.delete()
      leftOutput.delete()
      rightOutput.delete()
    }
  }

  @Test
  fun refusesToOverwriteTheInputRecording() {
    val input = File.createTempFile("clean-audio-source-", ".wav")
    try {
      writeWave(input, floatArrayOf(0.1f, -0.1f), 44_100)
      val originalInput = input.readBytes()

      assertEquals(1, AudioCleaningCli.run(arrayOf(input.path, input.path)))

      assertContentEquals(originalInput, input.readBytes())
    } finally {
      input.delete()
    }
  }

  private fun rms(
    samples: FloatArray,
    start: Int,
    end: Int,
  ): Double {
    var squaredTotal = 0.0
    for (index in start until end) {
      val sample = samples[index].toDouble()
      squaredTotal += sample * sample
    }
    return sqrt(squaredTotal / (end - start))
  }

  private fun writeWave(
    file: File,
    samples: FloatArray,
    sampleRate: Int,
  ) {
    val bytes = ByteBuffer.allocate(44 + samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
    bytes.put("RIFF".toByteArray(Charsets.US_ASCII))
    bytes.putInt(36 + samples.size * 2)
    bytes.put("WAVEfmt ".toByteArray(Charsets.US_ASCII))
    bytes.putInt(16)
    bytes.putShort(1.toShort())
    bytes.putShort(1.toShort())
    bytes.putInt(sampleRate)
    bytes.putInt(sampleRate * 2)
    bytes.putShort(2.toShort())
    bytes.putShort(16.toShort())
    bytes.put("data".toByteArray(Charsets.US_ASCII))
    bytes.putInt(samples.size * 2)
    samples.forEach { sample -> bytes.putShort((sample * Short.MAX_VALUE).toInt().toShort()) }
    file.writeBytes(bytes.array())
  }

  private fun writeStereoWave(
    file: File,
    leftSamples: FloatArray,
    rightSamples: FloatArray,
    sampleRate: Int,
  ) {
    val dataSize = leftSamples.size * 4
    val bytes = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
    bytes.put("RIFF".toByteArray(Charsets.US_ASCII))
    bytes.putInt(36 + dataSize)
    bytes.put("WAVEfmt ".toByteArray(Charsets.US_ASCII))
    bytes.putInt(16)
    bytes.putShort(1.toShort())
    bytes.putShort(2.toShort())
    bytes.putInt(sampleRate)
    bytes.putInt(sampleRate * 4)
    bytes.putShort(4.toShort())
    bytes.putShort(16.toShort())
    bytes.put("data".toByteArray(Charsets.US_ASCII))
    bytes.putInt(dataSize)
    for (index in leftSamples.indices) {
      bytes.putShort((leftSamples[index] * Short.MAX_VALUE).toInt().toShort())
      bytes.putShort((rightSamples[index] * Short.MAX_VALUE).toInt().toShort())
    }
    file.writeBytes(bytes.array())
  }
}
