package com.shaku.hero.audio

import com.shaku.hero.data.JvmMidiResourceReader
import com.shaku.hero.data.MidiParser
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertTrue

class DetectorDesktopMeasurementTest {
  @Test
  fun reportsShortestKojoReferenceDurations() {
    val data = MidiParser(JvmMidiResourceReader()).parseMidiFile("kojo_no_tsuki.mid")
    val notes =
      data.tracks
        .first { it.instrumentName == "Shakuhachi" }
        .notes
        .map { it.durationMs }
        .sorted()
    assertTrue(notes.isNotEmpty())
    val under45Ms = notes.count { it < 45L }
    println(
      "Kojo note durations: count=${notes.size}, min=${notes.first()}ms, " +
        "p10=${notes[(notes.size * 0.1).toInt()]}ms, median=${notes[notes.size / 2]}ms, under45ms=$under45Ms",
    )
  }

  @Test
  fun reportsExpectedNoteProcessingCost() {
    val sampleRate = 44100
    val callbackSize = 1024
    val frequency = 293.66f
    val samples =
      Array(8) { block ->
        FloatArray(callbackSize) { index ->
          val sample = block * callbackSize + index
          val phase = 2.0 * PI * frequency * sample / sampleRate
          (0.35 * sin(phase) + 0.12 * sin(phase * 2.0)).toFloat()
        }
      }
    val tunerPitches = ShakuhachiPitchDatabase.getPitches(ShakuhachiLength.L_1_8, ShakuhachiRegister.OTSU)
    val tunerMinimumFrequency = tunerPitches.minOf { it.frequency }
    val tunerMaximumFrequency = tunerPitches.maxOf { it.frequency }
    val transcriptionFrameSize = 2048
    val transcriptionSamples =
      Array(4) { block -> signalBlock(frequency, block, transcriptionFrameSize, sampleRate) }
    val transcriptionPitches = ShakuhachiPitchDatabase.getPitchesWithRegister(ShakuhachiLength.L_1_8)
    val transcriptionMinimumFrequency = transcriptionPitches.minOf { it.frequency }
    val transcriptionMaximumFrequency = transcriptionPitches.maxOf { it.frequency }
    val goertzel = GoertzelNoteDetector(useYinGuard = true)
    val yin = YinPitchDetector()
    val transcriptionYin = YinPitchDetector()
    repeat(100) { index ->
      goertzel.detectExpectedNote(samples[index % samples.size], sampleRate, frequency, 0.8f)
      yin.detectPitch(samples[index % samples.size], sampleRate, tunerMinimumFrequency, tunerMaximumFrequency)
      transcriptionYin.detectPitch(
        transcriptionSamples[index % transcriptionSamples.size],
        sampleRate,
        transcriptionMinimumFrequency,
        transcriptionMaximumFrequency,
      )
    }

    val goertzelNanos =
      measureCalls(2000) { index ->
        goertzel.detectExpectedNote(samples[index % samples.size], sampleRate, frequency, 0.8f)
      }
    val yinNanos =
      measureCalls(2000) { index ->
        yin.detectPitch(samples[index % samples.size], sampleRate, tunerMinimumFrequency, tunerMaximumFrequency)
      }
    val transcriptionYinNanos =
      measureCalls(2000) { index ->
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
      "Detector desktop=${System.getProperty("os.name")}/${System.getProperty("os.arch")}, " +
        "callback=${callbackSize * 1000.0 / sampleRate}ms, " +
        "Goertzel+YIN mean/p50/p95/p99=${mean(goertzelNanos) / 1_000_000.0}/" +
        "$goertzelP50Ms/$goertzelP95Ms/$goertzelP99Ms ms " +
        "(${goertzelP95Ms / (callbackBudgetNanos / 1_000_000.0) * 100.0}% callback budget), " +
        "YIN tuner mean/p50/p95/p99=${mean(yinNanos) / 1_000_000.0}/" +
        "$yinP50Ms/$yinP95Ms/$yinP99Ms ms, " +
        "YIN transcription 2048/512 mean/p95=" +
        "${mean(transcriptionYinNanos) / 1_000_000.0}/" +
        "$transcriptionP95Ms ms " +
        "(${transcriptionP95Ms / (transcriptionHopBudgetNanos / 1_000_000.0) * 100.0}% hop budget)",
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
      val phase = 2.0 * PI * frequency * sample / sampleRate
      (0.35 * sin(phase) + 0.12 * sin(phase * 2.0)).toFloat()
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
