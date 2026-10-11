package com.shaku.hero.audio

import android.media.AudioFormat
import android.media.AudioRecord
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DetectorDeviceMeasurementTest {
  @Test
  fun reportsExpectedNoteLatencyAndProcessingCost() {
    val sampleRate = 44100
    val minBufferBytes =
      AudioRecord.getMinBufferSize(
        sampleRate,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_FLOAT,
      )
    val minBufferFrames = if (minBufferBytes > 0) (minBufferBytes + 3) / 4 else 1024
    val callbackSize = maxOf(1024, minBufferFrames)
    val expectedFrequency = 293.66f
    val wrongFrequency = 440f
    val detector = GoertzelNoteDetector(useYinGuard = true)
    val wrongBlocks = Array(4) { block -> signalBlock(wrongFrequency, block, callbackSize, sampleRate) }
    val targetBlocks = Array(8) { block -> signalBlock(expectedFrequency, block + wrongBlocks.size, callbackSize, sampleRate) }

    wrongBlocks.forEach { block ->
      assertFalse(detector.detectExpectedNote(block, sampleRate, expectedFrequency, 0.8f).isExpected)
    }
    var firstAcceptedBlock = -1
    targetBlocks.forEachIndexed { index, block ->
      if (firstAcceptedBlock == -1 && detector.detectExpectedNote(block, sampleRate, expectedFrequency, 0.8f).isExpected) {
        firstAcceptedBlock = index
      }
    }
    assertTrue("Detector did not recover after switching to the expected note", firstAcceptedBlock >= 0)
    val switchLatencyMs = (firstAcceptedBlock + 1) * callbackSize * 1000.0 / sampleRate

    val benchmarkSamples = Array(8) { block -> signalBlock(expectedFrequency, block, callbackSize, sampleRate) }
    val tunerPitches = ShakuhachiPitchDatabase.getPitches(ShakuhachiLength.L_1_8, ShakuhachiRegister.OTSU)
    val tunerMinimumFrequency = tunerPitches.minOf { it.frequency }
    val tunerMaximumFrequency = tunerPitches.maxOf { it.frequency }
    val transcriptionFrameSize = 2048
    val transcriptionSamples = Array(4) { block -> signalBlock(expectedFrequency, block, transcriptionFrameSize, sampleRate) }
    val transcriptionPitches = ShakuhachiPitchDatabase.getPitchesWithRegister(ShakuhachiLength.L_1_8)
    val transcriptionMinimumFrequency = transcriptionPitches.minOf { it.frequency }
    val transcriptionMaximumFrequency = transcriptionPitches.maxOf { it.frequency }
    val goertzel = GoertzelNoteDetector(useYinGuard = true)
    val yin = YinPitchDetector()
    val transcriptionYin = YinPitchDetector()
    repeat(100) { index ->
      goertzel.detectExpectedNote(benchmarkSamples[index % benchmarkSamples.size], sampleRate, expectedFrequency, 0.8f)
      yin.detectPitch(
        benchmarkSamples[index % benchmarkSamples.size],
        sampleRate,
        tunerMinimumFrequency,
        tunerMaximumFrequency,
      )
      transcriptionYin.detectPitch(
        transcriptionSamples[index % transcriptionSamples.size],
        sampleRate,
        transcriptionMinimumFrequency,
        transcriptionMaximumFrequency,
      )
    }

    val goertzelNanos =
      measureCalls(1000) { index ->
        goertzel.detectExpectedNote(benchmarkSamples[index % benchmarkSamples.size], sampleRate, expectedFrequency, 0.8f)
      }
    val yinNanos =
      measureCalls(1000) { index ->
        yin.detectPitch(
          benchmarkSamples[index % benchmarkSamples.size],
          sampleRate,
          tunerMinimumFrequency,
          tunerMaximumFrequency,
        )
      }
    val transcriptionYinNanos =
      measureCalls(1000) { index ->
        transcriptionYin.detectPitch(
          transcriptionSamples[index % transcriptionSamples.size],
          sampleRate,
          transcriptionMinimumFrequency,
          transcriptionMaximumFrequency,
        )
      }
    val callbackBudgetNanos = callbackSize * 1_000_000_000.0 / sampleRate
    val transcriptionHopBudgetNanos = 512 * 1_000_000_000.0 / sampleRate
    val goertzelP50Ms = percentile(goertzelNanos, 0.5) / 1_000_000.0
    val goertzelP95Ms = percentile(goertzelNanos, 0.95) / 1_000_000.0
    val goertzelP99Ms = percentile(goertzelNanos, 0.99) / 1_000_000.0
    val yinP50Ms = percentile(yinNanos, 0.5) / 1_000_000.0
    val yinP95Ms = percentile(yinNanos, 0.95) / 1_000_000.0
    val yinP99Ms = percentile(yinNanos, 0.99) / 1_000_000.0
    val transcriptionP95Ms = percentile(transcriptionYinNanos, 0.95) / 1_000_000.0

    println(
      "Detector device=${Build.MODEL} API=${Build.VERSION.SDK_INT}, " +
        "AudioRecord-min-buffer=${minBufferFrames}frames, " +
        "callback=${callbackSize * 1000.0 / sampleRate}ms, " +
        "target recovery=${switchLatencyMs}ms, " +
        "Goertzel+YIN mean/p50/p95/p99=${mean(goertzelNanos) / 1_000_000.0}/" +
        "$goertzelP50Ms/$goertzelP95Ms/$goertzelP99Ms ms " +
        "(${goertzelP95Ms / (callbackBudgetNanos / 1_000_000.0) * 100.0}% callback budget), " +
        "YIN tuner mean/p50/p95/p99=${mean(yinNanos) / 1_000_000.0}/" +
        "$yinP50Ms/$yinP95Ms/$yinP99Ms ms, " +
        "YIN transcription 2048/512 mean/p95=" +
        "${mean(transcriptionYinNanos) / 1_000_000.0}/" +
        "$transcriptionP95Ms ms " +
        "(${percentile(transcriptionYinNanos, 0.95) / transcriptionHopBudgetNanos * 100.0}% hop budget)",
    )
  }

  private fun signalBlock(
    frequency: Float,
    block: Int,
    size: Int,
    sampleRate: Int,
  ): FloatArray =
    FloatArray(size) { index ->
      val sample = block * size + index
      val phase = 2.0 * Math.PI * frequency * sample / sampleRate
      (0.35 * kotlin.math.sin(phase) + 0.12 * kotlin.math.sin(phase * 2.0)).toFloat()
    }

  private fun measureCalls(
    count: Int,
    block: (Int) -> Unit,
  ): LongArray {
    val elapsed = LongArray(count)
    for (index in elapsed.indices) {
      val start = System.nanoTime()
      block(index)
      elapsed[index] = System.nanoTime() - start
    }
    elapsed.sort()
    return elapsed
  }

  private fun mean(sortedNanos: LongArray): Double = sortedNanos.average()

  private fun percentile(
    sortedNanos: LongArray,
    percentile: Double,
  ): Long {
    val index = ((sortedNanos.size - 1) * percentile).toInt()
    return sortedNanos[index]
  }
}
