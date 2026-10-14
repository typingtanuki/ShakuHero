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
  fun reportsMinimumReliableSyntheticTranscriptionDuration() {
    val length = ShakuhachiLength.L_1_8
    val sampleRates = listOf(22050, 44100)
    val durationsMs = listOf(20, 40, 60, 80, 100, 125, 160, 200, 250, 300)
    val noiseLevels = listOf(0.0, 0.05)
    val pitches = ShakuhachiPitchDatabase.getPitchesWithRegister(length).sortedBy { it.frequency }
    val representativePitches = listOf(pitches.first(), pitches[pitches.size / 2], pitches.last())

    for (sampleRate in sampleRates) {
      for (noiseLevel in noiseLevels) {
        var detectedPitchCount = 0
        for (pitch in representativePitches) {
          val expectedPitch =
            ShakuhachiPitchDatabase.findClosestPitchWithRegister(pitch.frequency, length)?.pitch
              ?: error("No registered pitch for ${pitch.frequency}Hz")
          val transcriptions =
            durationsMs.map { durationMs ->
              val samples = toneWithTrailingSilence(pitch.frequency, sampleRate, durationMs, noiseLevel)
              FluteTranscriptionEngine().transcribe(
                samples,
                sampleRate,
                FluteTranscriptionEngine.TranscriptionConfig(length, bpm = 120),
              )
            }
          val detected =
            transcriptions.map { notes ->
              notes.any { it.note == expectedPitch.note && it.register == expectedPitch.register }
            }
          val minimumReliableIndex =
            detected.indices.firstOrNull { index ->
              (index until detected.size).all { detected[it] }
            }
          println(
            "Synthetic minimum ${pitch.note}/${pitch.register} maps to " +
              "${expectedPitch.note}/${expectedPitch.register} at ${sampleRate}Hz noise=$noiseLevel: " +
              "${minimumReliableIndex?.let { durationsMs[it] } ?: "not reliable by ${durationsMs.last()}ms"}, " +
              "frequency=${pitch.frequency}, detected=${durationsMs.zip(detected)}, " +
              "at300ms=${transcriptions.last().joinToString { "${it.note}/${it.register}" }}",
          )
          if (detected.last()) detectedPitchCount++
        }
        assertTrue(
          detectedPitchCount >= 2,
          "At least two representative pitches should be detected at 300ms for ${sampleRate}Hz noise=$noiseLevel",
        )
      }
    }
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

  @Test
  fun reportsFullTranscriptionSessionChunkCost() {
    val sampleRate = 44100
    val chunkSize = 512
    val chunkCount = 256
    val frequency = 400.0
    val samples =
      FloatArray(chunkSize * chunkCount) { index ->
        val phase = 2.0 * PI * frequency * index / sampleRate
        (0.35 * sin(phase) + 0.12 * sin(2.0 * phase)).toFloat()
      }
    val session =
      FluteTranscriptionEngine().createSession(
        FluteTranscriptionEngine.TranscriptionConfig(ShakuhachiLength.L_1_8, bpm = 80),
        sampleRate,
        samples.size * 1000L / sampleRate,
      )
    val chunk = FloatArray(chunkSize)
    val elapsed = LongArray(chunkCount)
    for (blockIndex in 0 until chunkCount) {
      samples.copyInto(chunk, 0, blockIndex * chunkSize, (blockIndex + 1) * chunkSize)
      val start = System.nanoTime()
      session.addSamples(chunk)
      elapsed[blockIndex] = System.nanoTime() - start
    }
    elapsed.sort()
    assertTrue(session.finish().isNotEmpty(), "Synthetic transcription produced no notes")

    val p50Ms = percentile(elapsed, 0.5) / 1_000_000.0
    val p95Ms = percentile(elapsed, 0.95) / 1_000_000.0
    val hopBudgetMs = chunkSize * 1000.0 / sampleRate
    println(
      "Transcription session desktop=${System.getProperty("os.name")}/${System.getProperty("os.arch")}, " +
        "512-sample addSamples p50/p95=${"%.3f".format(p50Ms)}/${"%.3f".format(p95Ms)} ms " +
        "(${"%.1f".format(p95Ms / hopBudgetMs * 100.0)}% hop budget)",
    )
  }

  private fun toneWithTrailingSilence(
    frequency: Float,
    sampleRate: Int,
    durationMs: Int,
    noiseLevel: Double,
  ): FloatArray {
    val toneSamples = durationMs * sampleRate / 1000
    val samples = FloatArray(toneSamples + sampleRate / 5)
    for (sample in 0 until toneSamples) {
      val phase = 2.0 * PI * frequency * sample / sampleRate
      val baseTone = 0.35 * sin(phase) + 0.12 * sin(phase * 2.0)
      val noiseValue = (((sample * 1103515245L + 12345L) shr 16) and 0x7fffL) / 16383.5 - 1.0
      samples[sample] = (baseTone + noiseLevel * noiseValue).toFloat()
    }
    return samples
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
