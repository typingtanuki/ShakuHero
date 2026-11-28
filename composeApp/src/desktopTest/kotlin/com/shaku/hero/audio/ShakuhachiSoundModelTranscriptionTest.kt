package com.shaku.hero.audio

import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiPitchDatabase
import com.shaku.hero.data.ShakuhachiRegister
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import java.io.File
import javax.sound.sampled.AudioSystem
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertTrue

class ShakuhachiSoundModelTranscriptionTest {
  @Test
  fun transcriptionRenderedWithSoundModelMatchesAzumaRecording() {
    val recording = readRecording(File("../media/test_data/AzumaKomoriuta.wav"))
    val length = ShakuhachiLength.L_1_8
    val bpm = 80
    val referenceNotes =
      FluteTranscriptionEngine().transcribe(
        recording.samples,
        recording.sampleRate,
        FluteTranscriptionEngine.TranscriptionConfig(length, bpm),
      )
    val rendered = renderWithSoundModel(referenceNotes, length, bpm, recording.sampleRate)
    val detectedNotes =
      FluteTranscriptionEngine().transcribe(
        rendered,
        recording.sampleRate,
        FluteTranscriptionEngine.TranscriptionConfig(length, bpm),
      )
    val expectedMapping = mappedNotes(referenceNotes)
    val actualMapping = mappedNotes(detectedNotes)
    val mappedCount = mappedSequenceLength(expectedMapping, actualMapping)
    val mappingPercent = mappedCount * 100f / expectedMapping.size
    val firstMismatchIndex =
      expectedMapping.indices.firstOrNull { index -> expectedMapping[index] != actualMapping.getOrNull(index) }
    val firstMismatchStartMs =
      firstMismatchIndex?.let { index ->
        referenceNotes.take(index).sumOf { note ->
          note.measuredDurationMs?.toDouble() ?: note.noteDuration * 15_000.0 / bpm
        }
      }
    val expectedNoteContext =
      referenceNotes
        .take(18)
        .mapIndexed { index, note ->
          "${index + 1}:${note.note}/${note.register}(${note.measuredDurationMs ?: note.noteDuration})"
        }.joinToString()
    val actualNoteContext =
      detectedNotes
        .take(18)
        .mapIndexed { index, note ->
          "${index + 1}:${note.note}/${note.register}(${note.measuredDurationMs ?: note.noteDuration})"
        }.joinToString()

    val sourceWindows = pitchWindows(recording.samples, recording.sampleRate)
    val renderedWindows = pitchWindows(rendered, recording.sampleRate)
    val sourceOnset = sourceWindows.indexOfFirst { it.pitch != null }
    val renderedOnset = renderedWindows.indexOfFirst { it.pitch != null }
    assertTrue(sourceOnset >= 0, "No pitched windows in the reference recording")
    assertTrue(renderedOnset >= 0, "No pitched windows in sound-model output")
    val sourceFromOnset = sourceWindows.drop(sourceOnset)
    val renderedFromOnset = renderedWindows.drop(renderedOnset)
    val pairedWindows = minOf(sourceFromOnset.size, renderedFromOnset.size)
    val pitchErrorsCents = mutableListOf<Float>()
    val volumeRatios = mutableListOf<Float>()
    for (index in 0 until pairedWindows) {
      val sourceWindow = sourceFromOnset[index]
      val renderedWindow = renderedFromOnset[index]
      val sourcePitch = sourceWindow.pitch ?: continue
      val renderedPitch = renderedWindow.pitch ?: continue
      pitchErrorsCents.add(centsDifference(sourcePitch, renderedPitch))
      if (renderedWindow.rms > 0f) volumeRatios.add(sourceWindow.rms / renderedWindow.rms)
    }
    val matchedPitches = pitchErrorsCents.count { it <= MAX_PITCH_ERROR_CENTS }
    val pitchMatchPercent = matchedPitches * 100f / pitchErrorsCents.size
    val volumeScale = median(volumeRatios)
    val volumeErrorsDb =
      volumeRatios.map { ratio -> abs(20f * log10(ratio / volumeScale)) }
    val matchedVolumes = volumeErrorsDb.count { it <= MAX_VOLUME_ERROR_DB }
    val volumeMatchPercent = matchedVolumes * 100f / volumeErrorsDb.size

    println(
      "Azuma Komoriuta / ShakuhachiSoundModel: " +
        "toneMapping=$mappedCount/${expectedMapping.size} (${"%.1f".format(mappingPercent)}%), " +
        "transcribed=${expectedMapping.size}, rerendered=${actualMapping.size}; " +
        "pitchMatching=$matchedPitches/${pitchErrorsCents.size} (${"%.1f".format(pitchMatchPercent)}%, " +
        "medianError=${"%.1f".format(median(pitchErrorsCents))}c); " +
        "volumeMatching=$matchedVolumes/${volumeErrorsDb.size} (${"%.1f".format(volumeMatchPercent)}%, " +
        "medianError=${"%.1f".format(median(volumeErrorsDb))}dB, " +
        "gainCorrection=${"%.1f".format(20f * log10(volumeScale))}dB), " +
        "firstMismatch=$firstMismatchIndex at ${firstMismatchStartMs?.toLong()}ms",
    )

    assertTrue(referenceNotes.isNotEmpty(), "The reference recording produced no transcription")
    assertTrue(rendered.isNotEmpty(), "The sound model produced no audio")
    assertTrue(actualMapping.isNotEmpty(), "The sound-model audio produced no transcription")
    assertTrue(pitchErrorsCents.isNotEmpty(), "No paired pitched windows to compare")
    assertTrue(
      mappingPercent >= 90f,
      "Tone mapping fell below 90%: $mappedCount/${expectedMapping.size}; " +
        "expected=$expectedNoteContext; actual=$actualNoteContext",
    )
    assertTrue(pitchMatchPercent >= 85f, "Pitch matching fell below 85%: $matchedPitches/${pitchErrorsCents.size}")
    assertTrue(volumeMatchPercent >= 80f, "Volume matching fell below 80%: $matchedVolumes/${volumeErrorsDb.size}")
  }

  private fun renderWithSoundModel(
    notes: List<ShakuhachiNoteWithRegister>,
    length: ShakuhachiLength,
    bpm: Int,
    sampleRate: Int,
  ): FloatArray {
    val pitches =
      ShakuhachiPitchDatabase
        .getPitchesWithRegister(length)
        .associate { pitch -> (pitch.note to pitch.register) to pitch.frequency }
    val durationsMs = notes.map { note -> note.measuredDurationMs ?: (note.noteDuration * 15_000.0 / bpm).toLong() }
    val samples =
      FloatArray(durationsMs.sumOf { duration -> (duration * sampleRate / 1000.0).roundToInt().coerceAtLeast(0) })
    val model = ShakuhachiSoundModel(sampleRate.toFloat())
    var frequency = 440f
    var sampleOffset = 0
    for (index in notes.indices) {
      val note = notes[index]
      if (note.hasRepeatArticulationAfter(notes.getOrNull(index - 1))) {
        model.triggerRepeatArticulation()
      }
      val durationSamples = (durationsMs[index] * sampleRate / 1000.0).roundToInt().coerceAtLeast(0)
      val isPitched = note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END
      if (isPitched) {
        frequency = pitches[note.note to note.register] ?: error("No pitch for ${note.note}/${note.register} at $length")
      }
      val startPressure = if (isPitched) (note.volume * note.expression).coerceIn(0f, 1f) else 0f
      val endVolume =
        if (note.volumeFadeCount > 0) {
          note.volume * (1f - note.volumeFadeCount * 0.25f)
        } else {
          note.volume + note.volumeCrescendoCount * 0.25f
        }
      val endPressure = if (isPitched) (endVolume * note.expression).coerceIn(0f, 1f) else 0f
      for (sampleIndex in 0 until durationSamples) {
        val progress =
          if (durationSamples <= 1) 1f else sampleIndex.toFloat() / (durationSamples - 1)
        val pressure = startPressure + (endPressure - startPressure) * progress
        samples[sampleOffset++] = model.nextSample(frequency, pressure, note.brightness)
      }
    }
    return samples
  }

  private fun readRecording(file: File): Recording {
    assertTrue(file.isFile, "Missing test recording: ${file.path}")
    return AudioSystem.getAudioInputStream(file).use { stream ->
      val format = stream.format
      require(format.channels == 1 && format.sampleSizeInBits == 16) { "Expected mono PCM16 WAV: $format" }
      val bytes = stream.readAllBytes()
      val samples =
        FloatArray(bytes.size / 2) { index ->
          val low = bytes[index * 2].toInt() and 0xff
          val high = bytes[index * 2 + 1].toInt()
          ((high shl 8) or low).toShort() / 32768f
        }
      Recording(samples, format.sampleRate.toInt())
    }
  }

  private fun pitchWindows(
    samples: FloatArray,
    sampleRate: Int,
  ): List<PitchWindow> {
    if (samples.size < FRAME_SIZE) return emptyList()
    val detector = YinPitchDetector()
    val windows = mutableListOf<PitchWindow>()
    for (start in 0..samples.size - FRAME_SIZE step HOP_SIZE) {
      val frame = samples.copyOfRange(start, start + FRAME_SIZE)
      val result = detector.detectPitch(frame, sampleRate)
      windows.add(
        PitchWindow(
          pitch = result.pitch.takeIf { result.confidence >= MIN_CONFIDENCE },
          rms = rootMeanSquare(frame),
        ),
      )
    }
    return windows
  }

  private fun mappedNotes(notes: List<ShakuhachiNoteWithRegister>): List<Pair<ShakuhachiNote, ShakuhachiRegister>> =
    notes
      .filter { note -> note.note != ShakuhachiNote.REST && note.note != ShakuhachiNote.PHRASE_END }
      .map { note -> note.note to note.register }

  private fun mappedSequenceLength(
    expected: List<Pair<ShakuhachiNote, ShakuhachiRegister>>,
    detected: List<Pair<ShakuhachiNote, ShakuhachiRegister>>,
  ): Int {
    var previous = IntArray(detected.size + 1)
    for (expectedNote in expected) {
      val current = IntArray(detected.size + 1)
      for (index in detected.indices) {
        current[index + 1] =
          if (expectedNote == detected[index]) {
            previous[index] + 1
          } else {
            maxOf(previous[index + 1], current[index])
          }
      }
      previous = current
    }
    return previous.last()
  }

  private fun rootMeanSquare(samples: FloatArray): Float =
    sqrt(samples.sumOf { sample -> sample.toDouble() * sample } / samples.size).toFloat()

  private fun median(values: List<Float>): Float {
    require(values.isNotEmpty())
    val sorted = values.sorted()
    return sorted[sorted.size / 2]
  }

  private fun centsDifference(
    first: Float,
    second: Float,
  ): Float = abs(1200f * kotlin.math.log2(first / second))

  private data class Recording(
    val samples: FloatArray,
    val sampleRate: Int,
  )

  private data class PitchWindow(
    val pitch: Float?,
    val rms: Float,
  )

  private companion object {
    const val FRAME_SIZE = 2048
    const val HOP_SIZE = 512
    const val MIN_CONFIDENCE = 0.35f
    const val MAX_PITCH_ERROR_CENTS = 100f
    const val MAX_VOLUME_ERROR_DB = 6f
  }
}
